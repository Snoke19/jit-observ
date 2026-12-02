import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useDebouncedApply} from '@/features/workbench/methods/hooks/useDebouncedApply.ts';

describe('useDebouncedApply', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('initializes draft from appliedValue and syncs when appliedValue changes', () => {
        const onApply = vi.fn();
        const {result, rerender} = renderHook(
            ({applied}: { applied: string }) => useDebouncedApply(applied, onApply, 300),
            {initialProps: {applied: 'alpha'}},
        );

        expect(result.current.draft).toBe('alpha');

        act(() => {
            result.current.setDraft('beta');
        });
        expect(result.current.draft).toBe('beta');

        rerender({applied: 'gamma'});
        expect(result.current.draft).toBe('gamma');
    });

    it('debounces onApply by delayMs and only fires with the latest value', () => {
        const onApply = vi.fn();
        const {result} = renderHook(() => useDebouncedApply('', onApply, 300));

        act(() => {
            result.current.setDraft('a');
        });
        act(() => {
            vi.advanceTimersByTime(200);
        });
        expect(onApply).not.toHaveBeenCalled();

        act(() => {
            result.current.setDraft('ab');
        });
        act(() => {
            vi.advanceTimersByTime(299);
        });
        expect(onApply).not.toHaveBeenCalled();

        act(() => {
            vi.advanceTimersByTime(1);
        });
        expect(onApply).toHaveBeenCalledTimes(1);
        expect(onApply).toHaveBeenCalledWith('ab');
    });

    it('skips onApply when trimmed draft equals trimmed appliedValue', () => {
        const onApply = vi.fn();
        const {result} = renderHook(() => useDebouncedApply('foo', onApply, 300));

        act(() => {
            result.current.setDraft('  foo  ');
        });
        act(() => {
            vi.advanceTimersByTime(500);
        });
        expect(onApply).not.toHaveBeenCalled();

        act(() => {
            result.current.setDraft(' foo ', {immediate: true});
        });
        expect(onApply).not.toHaveBeenCalled();
    });

    it('applies immediately when immediate option is set and cancels pending timer', () => {
        const onApply = vi.fn();
        const {result} = renderHook(() => useDebouncedApply('', onApply, 300));

        act(() => {
            result.current.setDraft('pending');
        });
        act(() => {
            result.current.setDraft('now', {immediate: true});
        });

        expect(onApply).toHaveBeenCalledTimes(1);
        expect(onApply).toHaveBeenCalledWith('now');

        act(() => {
            vi.advanceTimersByTime(500);
        });
        expect(onApply).toHaveBeenCalledTimes(1);
    });

    it('applyNow submits the current draft immediately', () => {
        const onApply = vi.fn();
        const {result} = renderHook(() => useDebouncedApply('', onApply, 300));

        act(() => {
            result.current.setDraft('query');
        });
        expect(onApply).not.toHaveBeenCalled();

        act(() => {
            result.current.applyNow();
        });
        expect(onApply).toHaveBeenCalledTimes(1);
        expect(onApply).toHaveBeenCalledWith('query');
    });

    it('reset clears draft and cancels any pending apply without invoking onApply', () => {
        const onApply = vi.fn();
        const {result} = renderHook(() => useDebouncedApply('initial', onApply, 300));

        act(() => {
            result.current.setDraft('changed');
        });
        act(() => {
            result.current.reset();
        });

        expect(result.current.draft).toBe('');

        act(() => {
            vi.advanceTimersByTime(500);
        });
        expect(onApply).not.toHaveBeenCalled();
    });

    it('cancel stops a pending apply while preserving draft', () => {
        const onApply = vi.fn();
        const {result} = renderHook(() => useDebouncedApply('', onApply, 300));

        act(() => {
            result.current.setDraft('typed');
        });
        act(() => {
            result.current.cancel();
        });

        expect(result.current.draft).toBe('typed');
        act(() => {
            vi.advanceTimersByTime(500);
        });
        expect(onApply).not.toHaveBeenCalled();
    });

    it('cancels pending timer when appliedValue changes or hook unmounts', () => {
        const onApply = vi.fn();
        const {result, rerender, unmount} = renderHook(
            ({applied}: { applied: string }) => useDebouncedApply(applied, onApply, 300),
            {initialProps: {applied: ''}},
        );

        act(() => {
            result.current.setDraft('first');
        });
        rerender({applied: 'external'});

        act(() => {
            vi.advanceTimersByTime(500);
        });
        expect(onApply).not.toHaveBeenCalled();

        act(() => {
            result.current.setDraft('second');
        });
        unmount();

        act(() => {
            vi.advanceTimersByTime(500);
        });
        expect(onApply).not.toHaveBeenCalled();
    });
});
