import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {useAsyncResource} from '@/hooks/useAsyncResource.ts';

function deferred<T>() {
    let resolve!: (value: T) => void;
    let reject!: (reason?: unknown) => void;
    const promise = new Promise<T>((res, rej) => {
        resolve = res;
        reject = rej;
    });
    return {promise, resolve, reject};
}

afterEach(() => {
    cleanup();
    vi.clearAllMocks();
});

describe('useAsyncResource', () => {
    it('stays idle until load is called when auto is false', async () => {
        const request = vi.fn().mockResolvedValue('value');
        const {result} = renderHook(() => useAsyncResource({key: 'a', request}));

        expect(result.current.status).toBe('idle');
        expect(request).not.toHaveBeenCalled();

        act(() => result.current.load());
        await waitFor(() => expect(result.current.status).toBe('ready'));

        expect(result.current.data).toBe('value');
        expect(request).toHaveBeenCalledTimes(1);
    });

    it('loads automatically when auto is true', async () => {
        const response = deferred<string>();
        const request = vi.fn(() => response.promise);
        const {result} = renderHook(() => useAsyncResource({key: 'a', request, auto: true}));

        expect(request).toHaveBeenCalledTimes(1);
        expect(result.current.status).toBe('loading');

        await act(async () => {
            response.resolve('value');
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.status).toBe('ready'));

        expect(result.current.data).toBe('value');
    });

    it('does not duplicate a pending request and does not reload a ready key through load', async () => {
        const response = deferred<string>();
        const request = vi.fn(() => response.promise);
        const {result} = renderHook(() => useAsyncResource({key: 'a', request}));

        act(() => {
            result.current.load();
            result.current.load();
        });
        expect(request).toHaveBeenCalledTimes(1);
        expect(result.current.status).toBe('loading');

        await act(async () => {
            response.resolve('value');
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.status).toBe('ready'));

        act(() => result.current.load());
        expect(request).toHaveBeenCalledTimes(1);
    });

    it('allows retrying a failed request', async () => {
        const failure = new Error('boom');
        const request = vi.fn()
            .mockRejectedValueOnce(failure)
            .mockResolvedValueOnce('recovered');
        const {result} = renderHook(() => useAsyncResource({key: 'a', request}));

        act(() => result.current.load());
        await waitFor(() => expect(result.current.status).toBe('error'));
        expect(result.current.error).toBe(failure);

        act(() => result.current.load());
        await waitFor(() => expect(result.current.status).toBe('ready'));
        expect(result.current.data).toBe('recovered');
        expect(request).toHaveBeenCalledTimes(2);
    });

    it('cancels the in-flight request when the key changes', async () => {
        const calls: Array<{ signal: AbortSignal; response: ReturnType<typeof deferred<string>> }> = [];
        const request = vi.fn((signal: AbortSignal) => {
            const response = deferred<string>();
            calls.push({signal, response});
            return response.promise;
        });
        const {result, rerender} = renderHook(
            ({key}: { key: string }) => useAsyncResource({key, request, auto: true}),
            {initialProps: {key: 'a'}},
        );

        expect(calls).toHaveLength(1);
        expect(calls[0].signal.aborted).toBe(false);

        rerender({key: 'b'});
        expect(calls).toHaveLength(2);
        expect(calls[0].signal.aborted).toBe(true);
        expect(calls[1].signal.aborted).toBe(false);

        await act(async () => {
            calls[1].response.resolve('b');
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.data).toBe('b'));
    });

    it('cancels the in-flight request on unmount', () => {
        let signal: AbortSignal | null = null;
        const request = vi.fn((requestSignal: AbortSignal) => {
            signal = requestSignal;
            return deferred<string>().promise;
        });
        const {unmount} = renderHook(() => useAsyncResource({key: 'a', request, auto: true}));

        expect(signal).not.toBeNull();
        expect(signal!.aborted).toBe(false);

        unmount();
        expect(signal!.aborted).toBe(true);
    });

    it('keeps previous data while an automatic refresh is loading', async () => {
        const first = deferred<string>();
        const second = deferred<string>();
        const request = vi.fn()
            .mockImplementationOnce(() => first.promise)
            .mockImplementationOnce(() => second.promise);
        const {result, rerender} = renderHook(
            ({revision}: { revision: number }) => useAsyncResource({key: 'a', request, auto: true, revision}),
            {initialProps: {revision: 0}},
        );

        await act(async () => {
            first.resolve('old');
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.status).toBe('ready'));

        rerender({revision: 1});
        expect(request).toHaveBeenCalledTimes(2);
        expect(result.current.status).toBe('loading');
        expect(result.current.data).toBe('old');

        await act(async () => {
            second.resolve('new');
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.status).toBe('ready'));
        expect(result.current.data).toBe('new');
    });

    it('ignores a stale response from an earlier refresh of the same key', async () => {
        const responses: Array<ReturnType<typeof deferred<string>>> = [];
        const request = vi.fn(() => {
            const response = deferred<string>();
            responses.push(response);
            return response.promise;
        });
        const {result, rerender} = renderHook(
            ({revision}: { revision: number }) => useAsyncResource({key: 'a', request, auto: true, revision}),
            {initialProps: {revision: 0}},
        );

        expect(responses).toHaveLength(1);
        rerender({revision: 1});
        expect(responses).toHaveLength(2);
        expect(result.current.status).toBe('loading');

        await act(async () => {
            responses[1].resolve('new');
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.data).toBe('new'));

        await act(async () => {
            responses[0].resolve('old');
            await Promise.resolve();
        });
        expect(result.current.status).toBe('ready');
        expect(result.current.data).toBe('new');
    });
});
