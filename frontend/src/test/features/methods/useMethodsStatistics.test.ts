import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {useMethodsStatistics} from '@/features/workbench/methods/hooks/useMethodsStatistics.ts';
import type {CompiledMethodsStatistics} from '@/lib/api/types.ts';

const fetchMock = vi.fn();

function seedStatistics(overrides: Partial<CompiledMethodsStatistics> = {}): CompiledMethodsStatistics {
    return {
        compiledMemberCount: 2,
        compilationCount: 3,
        emittedCount: 2,
        failedCount: 1,
        staleCount: 0,
        compilersCount: {C2: 2},
        compilationKindsCount: {OSR: 1},
        levelsCount: {LEVEL_4: 2},
        nativeBytesKnown: 2048,
        ...overrides,
    };
}

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function deferred<T>() {
    let resolve!: (value: T) => void;
    let reject!: (reason?: unknown) => void;
    const promise = new Promise<T>((res, rej) => {
        resolve = res;
        reject = rej;
    });
    return {promise, resolve, reject};
}

type PendingCall = {
    url: string;
    signal: AbortSignal | null;
    deferred: ReturnType<typeof deferred<Response>>;
};

function renderMetadata(initialProps = {workspaceId: 'ws-1', sessionId: 'sess-1', refreshSignal: 0}) {
    return renderHook(
        (props: typeof initialProps) => useMethodsStatistics(props),
        {initialProps},
    );
}

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('useMethodsStatistics', () => {
    it('loads statistics successfully without fetching package options', async () => {
        vi.stubGlobal('fetch', fetchMock);
        fetchMock.mockImplementation(async (input) => {
            const pathname = String(input).split('?')[0];
            if (pathname.endsWith('/methods/statistics')) {
                return jsonResponse(seedStatistics());
            }
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
        });

        const {result} = renderMetadata();

        expect(result.current.kind).toBe('initial');
        await waitFor(() => expect(result.current.kind).toBe('ready'));

        if (result.current.kind === 'ready') {
            expect(result.current.statistics).toEqual(seedStatistics());
        }

        expect(fetchMock).toHaveBeenCalledTimes(1);
        const [input, init] = fetchMock.mock.calls[0];
        expect(String(input)).toMatch(/\/methods\/statistics$/);
        expect((init as RequestInit).signal).toBeInstanceOf(AbortSignal);
    });

    it('does not update state from requests aborted by a session change', async () => {
        vi.stubGlobal('fetch', fetchMock);
        const calls: PendingCall[] = [];
        fetchMock.mockImplementation((input, init) => {
            const deferredResponse = deferred<Response>();
            calls.push({
                url: String(input),
                signal: (init as RequestInit | undefined)?.signal ?? null,
                deferred: deferredResponse,
            });
            return deferredResponse.promise;
        });

        const {result, rerender} = renderMetadata();
        expect(calls).toHaveLength(1);

        rerender({workspaceId: 'ws-1', sessionId: 'sess-2', refreshSignal: 0});
        expect(calls).toHaveLength(2);
        expect(calls[0].signal?.aborted).toBe(true);
        expect(calls[1].signal?.aborted).toBe(false);

        // Resolving the superseded session's request must not update state.
        await act(async () => {
            calls[0].deferred.resolve(jsonResponse(seedStatistics({compiledMemberCount: 99})));
            await Promise.resolve();
        });
        expect(result.current.kind).toBe('initial');

        // The current session's request still applies.
        await act(async () => {
            calls[1].deferred.resolve(jsonResponse(seedStatistics({compiledMemberCount: 7})));
        });
        await waitFor(() => expect(result.current.kind).toBe('ready'));

        if (result.current.kind === 'ready') {
            expect(result.current.statistics.compiledMemberCount).toBe(7);
        }
    });

    it('surfaces errors during initial loading', async () => {
        vi.stubGlobal('fetch', fetchMock);
        fetchMock.mockResolvedValue(
            jsonResponse({code: 'INTERNAL_ERROR', message: 'statistics exploded'}, 500),
        );

        const {result} = renderMetadata();

        await waitFor(() => expect(result.current.kind).toBe('error'));
        if (result.current.kind === 'error') {
            expect(result.current.error).toMatchObject({code: 'INTERNAL_ERROR', status: 500});
        }
    });

    it('keeps previously loaded metadata visible while a refresh is in flight', async () => {
        vi.stubGlobal('fetch', fetchMock);
        fetchMock.mockImplementation(async () => jsonResponse(seedStatistics()));

        const {result, rerender} = renderMetadata();
        await waitFor(() => expect(result.current.kind).toBe('ready'));
        if (result.current.kind === 'ready') {
            expect(result.current.statistics.compiledMemberCount).toBe(2);
        }

        const refresh = deferred<Response>();
        fetchMock.mockImplementationOnce(() => refresh.promise);
        rerender({workspaceId: 'ws-1', sessionId: 'sess-1', refreshSignal: 1});

        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(result.current.kind).toBe('ready');
        if (result.current.kind === 'ready') {
            expect(result.current.statistics.compiledMemberCount).toBe(2);
        }

        await act(async () => {
            refresh.resolve(jsonResponse(seedStatistics({compiledMemberCount: 7})));
        });
        await waitFor(() => expect(result.current.kind).toBe('ready'));
        if (result.current.kind === 'ready') {
            expect(result.current.statistics.compiledMemberCount).toBe(7);
        }
    });

    it('preserves previously loaded metadata when a refresh fails', async () => {
        vi.stubGlobal('fetch', fetchMock);
        fetchMock.mockImplementation(async () => jsonResponse(seedStatistics()));

        const {result, rerender} = renderMetadata();
        await waitFor(() => expect(result.current.kind).toBe('ready'));

        // A refresh (new signal) whose request fails keeps the stale data.
        fetchMock.mockImplementation(async () =>
            jsonResponse({code: 'INTERNAL_ERROR', message: 'refresh exploded'}, 500),
        );
        rerender({workspaceId: 'ws-1', sessionId: 'sess-1', refreshSignal: 1});

        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
        await act(async () => {
            await Promise.resolve();
        });

        expect(result.current.kind).toBe('ready');
        if (result.current.kind === 'ready') {
            expect(result.current.statistics).toEqual(seedStatistics());
        }
    });

    it('never exposes session A statistics as session B statistics after switching sessions', async () => {
        vi.stubGlobal('fetch', fetchMock);
        const calls: PendingCall[] = [];
        fetchMock.mockImplementation((input, init) => {
            const deferredResponse = deferred<Response>();
            calls.push({
                url: String(input),
                signal: (init as RequestInit | undefined)?.signal ?? null,
                deferred: deferredResponse,
            });
            return deferredResponse.promise;
        });

        const {result, rerender} = renderMetadata(); // session A (sess-1)

        // 1. Session A loads successfully.
        expect(calls).toHaveLength(1);
        await act(async () => {
            calls[0].deferred.resolve(jsonResponse(seedStatistics({compiledMemberCount: 11})));
        });
        await waitFor(() => expect(result.current.kind).toBe('ready'));
        if (result.current.kind === 'ready') {
            expect(result.current.statistics.compiledMemberCount).toBe(11);
        }

        // 2-3. Switch to session B: B begins loading, A's statistics are not exposed.
        rerender({workspaceId: 'ws-1', sessionId: 'sess-2', refreshSignal: 0});
        expect(calls).toHaveLength(2);
        expect(calls[0].signal?.aborted).toBe(true);
        expect(result.current.kind).toBe('initial');

        // 4. Session B's request fails.
        await act(async () => {
            calls[1].deferred.resolve(jsonResponse({code: 'INTERNAL_ERROR', message: 'session B failed'}, 500));
        });
        await waitFor(() => expect(result.current.kind).toBe('error'));

        // 5. Session A's statistics were never displayed as session B's statistics.
        expect(result.current.kind).not.toBe('ready');
    });
});
