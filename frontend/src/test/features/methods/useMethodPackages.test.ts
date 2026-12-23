import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {useMethodPackages} from '@/features/workbench/methods/hooks/useMethodPackages.ts';

const fetchMock = vi.fn();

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
    response: ReturnType<typeof deferred<Response>>;
};

function queueFetch() {
    const calls: PendingCall[] = [];
    fetchMock.mockImplementation((input, init) => {
        const response = deferred<Response>();
        calls.push({
            url: String(input),
            signal: (init as RequestInit | undefined)?.signal ?? null,
            response,
        });
        return response.promise;
    });
    return calls;
}

function renderPackages(initialProps = {workspaceId: 'ws-1', sessionId: 'sess-1'}) {
    return renderHook(
        (props: typeof initialProps) => useMethodPackages(props),
        {initialProps},
    );
}

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('useMethodPackages', () => {
    it('loads lazily, ignores duplicate calls while loading, and does not refetch after success', async () => {
        vi.stubGlobal('fetch', fetchMock);
        const calls = queueFetch();

        const {result} = renderPackages();
        expect(fetchMock).not.toHaveBeenCalled();
        expect(result.current.packages).toEqual([]);
        expect(result.current.packagesLoading).toBe(false);
        expect(result.current.packagesLoaded).toBe(false);

        act(() => {
            result.current.loadPackages();
            result.current.loadPackages();
        });
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(result.current.packagesLoading).toBe(true);

        await act(async () => {
            calls[0].response.resolve(jsonResponse({'com.demo': 3}));
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.packagesLoaded).toBe(true));
        expect(result.current.packages).toEqual([{name: 'com.demo', count: 3}]);
        expect(result.current.packagesError).toBeNull();

        act(() => result.current.loadPackages());
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('allows retrying after a failed request', async () => {
        vi.stubGlobal('fetch', fetchMock);
        fetchMock
            .mockResolvedValueOnce(jsonResponse({code: 'INTERNAL_ERROR', message: 'boom'}, 500))
            .mockResolvedValueOnce(jsonResponse({'org.example': 2}));

        const {result} = renderPackages();
        act(() => result.current.loadPackages());
        await waitFor(() => expect(result.current.packagesError).not.toBeNull());
        expect(result.current.packagesLoaded).toBe(false);
        expect(fetchMock).toHaveBeenCalledTimes(1);

        act(() => result.current.loadPackages());
        await waitFor(() => expect(result.current.packagesLoaded).toBe(true));
        expect(result.current.packages).toEqual([{name: 'org.example', count: 2}]);
        expect(result.current.packagesError).toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('resets packages when the session changes and never exposes the previous session data', async () => {
        vi.stubGlobal('fetch', fetchMock);
        const calls = queueFetch();
        const {result, rerender} = renderPackages();

        act(() => result.current.loadPackages());
        await act(async () => {
            calls[0].response.resolve(jsonResponse({'com.demo.alpha': 5}));
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.packagesLoaded).toBe(true));
        expect(result.current.packages).toEqual([{name: 'com.demo.alpha', count: 5}]);

        rerender({workspaceId: 'ws-1', sessionId: 'sess-2'});
        expect(result.current.packages).toEqual([]);
        expect(result.current.packagesLoaded).toBe(false);
        expect(result.current.packagesError).toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(1);

        act(() => result.current.loadPackages());
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(calls[1].url).toContain('/workspaces/ws-1/sessions/sess-2/methods-packages');

        await act(async () => {
            calls[1].response.resolve(jsonResponse({'org.example': 7}));
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.packagesLoaded).toBe(true));
        expect(result.current.packages).toEqual([{name: 'org.example', count: 7}]);
    });

    it('resets packages when the workspace changes', async () => {
        vi.stubGlobal('fetch', fetchMock);
        const calls = queueFetch();
        const {result, rerender} = renderPackages();

        act(() => result.current.loadPackages());
        await act(async () => {
            calls[0].response.resolve(jsonResponse({'com.demo.alpha': 5}));
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.packagesLoaded).toBe(true));

        rerender({workspaceId: 'ws-2', sessionId: 'sess-1'});
        expect(result.current.packages).toEqual([]);
        expect(result.current.packagesLoaded).toBe(false);

        act(() => result.current.loadPackages());
        expect(calls).toHaveLength(2);
        expect(calls[1].url).toContain('/workspaces/ws-2/sessions/sess-1/methods-packages');
    });

    it('cancels a pending request on session change and ignores its late response', async () => {
        vi.stubGlobal('fetch', fetchMock);
        const calls = queueFetch();
        const {result, rerender} = renderPackages();

        act(() => result.current.loadPackages());
        expect(calls).toHaveLength(1);
        expect(result.current.packagesLoading).toBe(true);

        rerender({workspaceId: 'ws-1', sessionId: 'sess-2'});
        expect(calls[0].signal?.aborted).toBe(true);
        expect(result.current.packagesLoading).toBe(false);
        expect(result.current.packages).toEqual([]);

        await act(async () => {
            calls[0].response.resolve(jsonResponse({'com.demo.alpha': 5}));
            await Promise.resolve();
        });
        expect(result.current.packages).toEqual([]);
        expect(result.current.packagesLoaded).toBe(false);

        act(() => result.current.loadPackages());
        expect(calls).toHaveLength(2);
        expect(calls[1].url).toContain('/workspaces/ws-1/sessions/sess-2/methods-packages');

        await act(async () => {
            calls[1].response.resolve(jsonResponse({'org.example': 7}));
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.packagesLoaded).toBe(true));
        expect(result.current.packages).toEqual([{name: 'org.example', count: 7}]);
    });

    it('restarts loading when navigating from A to B and back to A', async () => {
        vi.stubGlobal('fetch', fetchMock);
        const calls = queueFetch();
        const {result, rerender} = renderPackages(); // session A

        act(() => result.current.loadPackages());
        expect(calls).toHaveLength(1);
        expect(calls[0].url).toContain('/sessions/sess-1/methods-packages');

        rerender({workspaceId: 'ws-1', sessionId: 'sess-2'}); // session B
        expect(calls[0].signal?.aborted).toBe(true);
        expect(result.current.packages).toEqual([]);

        rerender({workspaceId: 'ws-1', sessionId: 'sess-1'}); // back to session A
        expect(result.current.packagesLoading).toBe(false);
        expect(result.current.packages).toEqual([]);

        act(() => result.current.loadPackages());
        expect(calls).toHaveLength(2);
        expect(calls[1].url).toContain('/sessions/sess-1/methods-packages');
        expect(calls[1].signal?.aborted).toBe(false);

        await act(async () => {
            calls[0].response.resolve(jsonResponse({'stale.package': 1}));
            await Promise.resolve();
        });
        expect(result.current.packagesLoaded).toBe(false);

        await act(async () => {
            calls[1].response.resolve(jsonResponse({'fresh.package': 4}));
            await Promise.resolve();
        });
        await waitFor(() => expect(result.current.packagesLoaded).toBe(true));
        expect(result.current.packages).toEqual([{name: 'fresh.package', count: 4}]);
    });
});
