import {act, renderHook} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import {useDialogSubmit} from "@/hooks/useDialogSubmit.ts";

// Pull the option type off the hook without requiring it to be exported.
type Options = Parameters<typeof useDialogSubmit>[0];

type SubmitResult = 'success' | 'keep-open';

/** Creates a promise whose resolution we control from the test. */
function deferred<T = void>() {
    let resolve!: (value: T | PromiseLike<T>) => void;
    let reject!: (reason?: unknown) => void;
    const promise = new Promise<T>((res, rej) => {
        resolve = res;
        reject = rej;
    });
    return {promise, resolve, reject};
}

/** Mounts the hook with sensible defaults so each test only passes overrides. */
function setup(initialProps?: Partial<Options>) {
    const props: Options = {
        open: true,
        onOpenChange: vi.fn(),
        formatError: (e: unknown) => (e instanceof Error ? e.message : String(e)),
        ...initialProps,
    };

    const hook = renderHook((p: Options) => useDialogSubmit(p), {
        initialProps: props,
    });

    return {props, ...hook};
}

describe('useDialogSubmit', () => {
    describe('initial state', () => {
        it('starts with no pending submit and no error', () => {
            const {result} = setup();

            expect(result.current.submitting).toBe(false);
            expect(result.current.submitError).toBeNull();
        });
    });

    describe('submit', () => {
        it('sets submitting during flight and closes the dialog on success', async () => {
            const {result, props} = setup();
            const d = deferred<SubmitResult>();
            const action = vi.fn(() => d.promise);

            let p!: Promise<void>;
            act(() => {
                p = result.current.submit(action);
            });

            // Mid-flight assertions.
            expect(result.current.submitting).toBe(true);
            expect(result.current.submitError).toBeNull();
            expect(props.onOpenChange).not.toHaveBeenCalled();

            await act(async () => {
                d.resolve('success');
                await p;
            });

            // After completion.
            expect(result.current.submitting).toBe(false);
            expect(props.onOpenChange).toHaveBeenCalledWith(false);
        });

        it('treats a void return value as success and closes the dialog', async () => {
            const {result, props} = setup();
            const action = vi.fn(() => {
            });

            await act(async () => {
                await result.current.submit(action);
            });

            expect(props.onOpenChange).toHaveBeenCalledWith(false);
        });

        it("keeps the dialog open when the action returns 'keep-open'", async () => {
            const {result, props} = setup();
            const action = vi.fn(() => 'keep-open' as const);

            await act(async () => {
                await result.current.submit(action);
            });

            expect(props.onOpenChange).not.toHaveBeenCalled();
            expect(result.current.submitting).toBe(false);
        });

        it('formats and stores the error and keeps the dialog open on failure', async () => {
            const {result, props} = setup();
            const action = vi.fn(async () => {
                throw new Error('boom');
            });

            await act(async () => {
                await result.current.submit(action);
            });

            expect(result.current.submitting).toBe(false);
            expect(result.current.submitError).toBe('boom');
            expect(props.onOpenChange).not.toHaveBeenCalled();
        });

        it('clears any prior error when a new submit starts', async () => {
            const {result} = setup();
            act(() => {
                result.current.setSubmitError('old error');
            });

            const d = deferred<void>();
            act(() => {
                result.current.submit(() => d.promise);
            });

            expect(result.current.submitError).toBeNull();

            await act(async () => {
                d.resolve();
            });
        });

        it('allows retrying after a failed submit', async () => {
            const {result} = setup();
            const failing = vi.fn(async () => {
                throw new Error('boom');
            });
            await act(async () => {
                await result.current.submit(failing);
            });

            const succeeding = vi.fn(() => 'success' as const);
            await act(async () => {
                await result.current.submit(succeeding);
            });

            expect(succeeding).toHaveBeenCalledTimes(1);
        });

        it('ignores a second submit call while the first is in flight', async () => {
            const {result} = setup();
            const d = deferred<SubmitResult>();
            const action = vi.fn(() => d.promise);

            let p!: Promise<void>;
            act(() => {
                p = result.current.submit(action);
            });

            // Second call runs synchronously while the first is pending.
            await act(async () => {
                await result.current.submit(action);
            });
            expect(action).toHaveBeenCalledTimes(1);

            // Finish the first call — the action must still only have run once.
            await act(async () => {
                d.resolve('success');
                await p;
            });
            expect(action).toHaveBeenCalledTimes(1);
        });
    });

    describe('handleOpenChange', () => {
        it('forwards close through onOpenChange when no submit is in flight', () => {
            const {result, props} = setup();

            act(() => {
                result.current.handleOpenChange(false);
            });

            expect(props.onOpenChange).toHaveBeenCalledWith(false);
        });

        it('forwards open=true through onOpenChange', () => {
            const {result, props} = setup({open: false});

            act(() => {
                result.current.handleOpenChange(true);
            });

            expect(props.onOpenChange).toHaveBeenCalledWith(true);
        });

        it('blocks closing while a submit is in flight', async () => {
            const {result, props} = setup();
            const d = deferred<void>();

            act(() => {
                result.current.submit(() => d.promise);
            });

            act(() => {
                result.current.handleOpenChange(false);
            });

            expect(props.onOpenChange).not.toHaveBeenCalled();

            await act(async () => {
                d.resolve();
            });
        });

        it('clears the error when the user closes the dialog', () => {
            const {result} = setup();
            act(() => {
                result.current.setSubmitError('oops');
            });
            expect(result.current.submitError).toBe('oops');

            act(() => {
                result.current.handleOpenChange(false);
            });

            expect(result.current.submitError).toBeNull();
        });
    });

    describe('render-time state adjustment (open prop changes)', () => {
        it('clears the error when the open prop transitions', () => {
            const {result, rerender, props} = setup({open: true});

            act(() => {
                result.current.setSubmitError('oops');
            });
            expect(result.current.submitError).toBe('oops');

            // Simulate the parent closing the dialog.
            rerender({...props, open: false});

            expect(result.current.submitError).toBeNull();
        });

        it('clears the error when the open prop transitions from closed to open', () => {
            const {result, rerender, props} = setup({open: false});

            act(() => {
                result.current.setSubmitError('stale');
            });
            expect(result.current.submitError).toBe('stale');

            rerender({...props, open: true});

            expect(result.current.submitError).toBeNull();
        });

        it('does not clobber an error on re-renders where open did not change', () => {
            const {result, rerender, props} = setup({open: true});

            act(() => {
                result.current.setSubmitError('persistent');
            });

            // Re-render with identical props — the error must survive.
            rerender({...props});

            expect(result.current.submitError).toBe('persistent');
        });
    });

    describe('setSubmitError', () => {
        it('allows manual setting and clearing of the error', () => {
            const {result} = setup();

            act(() => {
                result.current.setSubmitError('local validation failed');
            });
            expect(result.current.submitError).toBe('local validation failed');

            act(() => {
                result.current.setSubmitError(null);
            });
            expect(result.current.submitError).toBeNull();
        });
    });
});

describe('useDialogSubmit — edge cases & potential bugs', () => {

    describe('error handling edge cases', () => {
        it('passes the original thrown value to formatError exactly once', async () => {
            const original = new Error('original');
            const formatError = vi.fn((e: unknown) => String(e));
            const {result} = setup({formatError});

            await act(async () => {
                await result.current.submit(async () => {
                    throw original;
                });
            });

            expect(formatError).toHaveBeenCalledTimes(1);
            expect(formatError).toHaveBeenCalledWith(original);
        });

        it('does NOT use truthiness for submitError — empty string is preserved', async () => {
            const {result} = setup({formatError: () => ''});
            await act(async () => {
                await result.current.submit(async () => {
                    throw new Error();
                });
            });
            // If the code used `submitError ?? fallback`, '' would still display.
            expect(result.current.submitError).toBe('');
            expect(result.current.submitError).not.toBeNull();
        });

        it('POTENTIAL BUG: formatError throwing loses the original error and rejects submit', async () => {
            const {result} = setup({
                formatError: () => {
                    throw new Error('formatError broke');
                },
            });

            await expect(
                act(async () => {
                    await result.current.submit(async () => {
                        throw new Error('user-facing error');
                    });
                }),
            ).rejects.toThrow('formatError broke');

            // The user sees NO error because submitError was never set.
            // This is arguably a bug: a broken formatter shouldn't swallow errors.
            expect(result.current.submitError).toBeNull();
        });

        it('resets submitting even when formatError throws', async () => {
            const {result} = setup({
                formatError: () => {
                    throw new Error('formatError broke');
                },
            });

            try {
                await act(async () => {
                    await result.current.submit(async () => {
                        throw new Error();
                    });
                });
            } catch {
                /* ignore — asserted elsewhere */
            }

            // finally still ran, so the lock is released.
            expect(result.current.submitting).toBe(false);
        });

        it('catches synchronous throws from a non-async action', async () => {
            const {result} = setup();
            await act(async () => {
                await result.current.submit(() => {
                    throw new Error('sync throw');
                });
            });
            expect(result.current.submitError).toBe('sync throw');
        });

        it('catches rejected promises from an async action', async () => {
            const {result} = setup();
            await act(async () => {
                await result.current.submit(() => Promise.reject(new Error('async reject')));
            });
            expect(result.current.submitError).toBe('async reject');
        });
    });

    describe('race conditions', () => {
        it('blocks rapid duplicate submits with an async action', async () => {
            const {result} = setup();
            const d = deferred<void>();
            const action = vi.fn(() => d.promise);

            act(() => {
                result.current.submit(action);
            });
            act(() => {
                result.current.submit(action);
            });

            expect(action).toHaveBeenCalledTimes(1);

            await act(async () => {
                d.resolve();
            });
        });

        it('POTENTIAL BUG: does NOT block rapid submits when the action throws synchronously', () => {
            const {result} = setup();
            const action = vi.fn(() => {
                throw new Error('sync');
            });

            // Both called before React can flush the submitting state update.
            act(() => {
                result.current.submit(action);
            });
            act(() => {
                result.current.submit(action);
            });

            // Because the `finally` block runs synchronously (no microtask yield
            // between start and finish when the action throws sync), the ref is
            // released before the second call sees it. Any side effects in the
            // action (e.g., increments, submissions) run twice.
            expect(action).toHaveBeenCalledTimes(2);
        });

        it('blocks close attempts while a submit is in flight', async () => {
            const {result, props} = setup();
            const d = deferred<void>();

            act(() => {
                result.current.submit(() => d.promise);
            });
            act(() => {
                result.current.handleOpenChange(false);
            });

            expect(props.onOpenChange).not.toHaveBeenCalled();

            await act(async () => {
                d.resolve();
            });
        });

        it('NOT A BUG but worth noting: calling onOpenChange(false) directly bypasses the guard', async () => {
            const {result, props} = setup();
            const d = deferred<void>();

            act(() => {
                result.current.submit(() => d.promise);
            });

            // Caller bypasses handleOpenChange entirely.
            act(() => {
                props.onOpenChange(false);
            });

            // The guard can't block this because it lives in handleOpenChange.
            // This is by design — the caller is expected to use handleOpenChange.
            expect(props.onOpenChange).toHaveBeenCalledWith(false);

            await act(async () => {
                d.resolve();
            });
        });

        it('uses the formatError captured at submit start, not a later one', async () => {
            const first = vi.fn(() => 'first-format');
            const second = vi.fn(() => 'second-format');
            const {result, rerender, props} = setup({formatError: first});

            const d = deferred<void>();
            let p!: Promise<void>;
            act(() => {
                p = result.current.submit(() => d.promise);
            });

            rerender({...props, formatError: second});

            await act(async () => {
                d.reject(new Error('x'));
                await p.catch(() => {
                });
            });

            expect(first).toHaveBeenCalled();
            expect(second).not.toHaveBeenCalled();
            expect(result.current.submitError).toBe('first-format');
        });

        it('uses the onOpenChange captured at submit start, not a later one', async () => {
            const first = vi.fn();
            const second = vi.fn();
            const {result, rerender, props} = setup({onOpenChange: first});

            const d = deferred<void>();
            let p!: Promise<void>;
            act(() => {
                p = result.current.submit(() => d.promise);
            });

            rerender({...props, onOpenChange: second});

            await act(async () => {
                d.resolve();
                await p;
            });

            // The in-flight submit calls the ORIGINAL onOpenChange.
            expect(first).toHaveBeenCalledWith(false);
            expect(second).not.toHaveBeenCalled();
        });
    });

    describe('state synchronization', () => {
        it('does not prevent submit while open is false', async () => {
            const {result, props} = setup({open: false});
            const action = vi.fn(() => 'success' as const);

            await act(async () => {
                await result.current.submit(action);
            });

            // There is no guard against submitting while closed.
            // If this is undesirable for your use case, add a check.
            expect(action).toHaveBeenCalledTimes(1);
            expect(props.onOpenChange).toHaveBeenCalledWith(false);
        });

        it('POTENTIAL BUG: handleOpenChange(false) clears error even if the parent rejects the close', () => {
            const {result, props} = setup({open: true});

            act(() => {
                result.current.setSubmitError('field validation failed');
            });

            // Parent's onOpenChange doesn't actually close — e.g., it re-validates
            // and refuses. But our error has already been wiped.
            act(() => {
                result.current.handleOpenChange(false);
            });

            // props.onOpenChange fired, but "open" is still true from our POV
            // (no rerender happened). Error is gone.
            expect(props.onOpenChange).toHaveBeenCalledWith(false);
            expect(result.current.submitError).toBeNull();
            // If you need the error to survive rejected closes, move the clear
            // into the render-time adjustment only.
        });

        it('preserves a manual setSubmitError through a no-op rerender', () => {
            const {result, rerender, props} = setup();
            act(() => {
                result.current.setSubmitError('manual');
            });
            rerender({...props});
            expect(result.current.submitError).toBe('manual');
        });

        it('overwrites a manual error if the submit errors', async () => {
            const {result} = setup();
            act(() => {
                result.current.setSubmitError('manual');
            });
            await act(async () => {
                await result.current.submit(async () => {
                    throw new Error('from action');
                });
            });
            expect(result.current.submitError).toBe('from action');
        });

        it('does NOT overwrite a manual error if the submit succeeds', async () => {
            const {result} = setup();
            const d = deferred<void>();
            let p!: Promise<void>;

            act(() => {
                p = result.current.submit(() => d.promise);
            });
            // Note: submit() cleared the error at the start. Now set a new one mid-flight.
            act(() => {
                result.current.setSubmitError('set mid-flight');
            });

            await act(async () => {
                d.resolve();
                await p;
            });

            // No code path clears the error on success (only on open transition).
            expect(result.current.submitError).toBe('set mid-flight');
        });
    });

    describe('render-time adjustment', () => {
        it('clears error when open transitions and only that', () => {
            const {result, rerender, props} = setup({open: false});
            act(() => {
                result.current.setSubmitError('stale');
            });

            rerender({...props, open: true});
            expect(result.current.submitError).toBeNull();
        });

        it('does not clear error when open does not change', () => {
            const {result, rerender, props} = setup({open: true});
            act(() => {
                result.current.setSubmitError('keep me');
            });
            rerender({...props, open: true});
            expect(result.current.submitError).toBe('keep me');
        });

        it('survives rapid open/close/open cycles', () => {
            const {result, rerender, props} = setup({open: true});
            act(() => {
                result.current.setSubmitError('initial');
            });

            rerender({...props, open: false});
            rerender({...props, open: true});
            rerender({...props, open: false});
            rerender({...props, open: true});

            expect(result.current.submitError).toBeNull();
        });
    });

    describe('unusual inputs', () => {
        it('treats null return as success', async () => {
            const {result, props} = setup();
            await act(async () => {
                await result.current.submit(() => null as unknown as 'success');
            });
            // null ?? 'success' === 'success'
            expect(props.onOpenChange).toHaveBeenCalledWith(false);
        });

        it('only closes on the exact string "success"', async () => {
            const {result, props} = setup();
            await act(async () => {
                await result.current.submit(() => 'SUCCESS' as unknown as 'success');
            });
            expect(props.onOpenChange).not.toHaveBeenCalled();
        });

        it('does not close on truthy non-"success" strings', async () => {
            const {result, props} = setup();
            await act(async () => {
                await result.current.submit(() => 'ok' as unknown as 'success');
            });
            expect(props.onOpenChange).not.toHaveBeenCalled();
        });
    });

    describe('unmounting', () => {
        it('does not throw if the component unmounts mid-submit', async () => {
            const {result, unmount} = setup();
            const d = deferred<void>();

            act(() => {
                result.current.submit(() => d.promise);
            });

            unmount();

            // React 18: setState after unmount is a silent no-op.
            await act(async () => {
                d.resolve();
            });
        });
    });
});