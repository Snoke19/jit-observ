import {afterEach, describe, expect, it, vi} from 'vitest';
import {
    loadSessionsList,
    sessionsLoader,
    workspaceContextLoader,
    WorkspaceNotFoundError,
} from '@/features/sessions/sessionsLoader.ts';
import {API_BASE_URL} from "@/lib/api/client.ts";

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

type LoaderArgs = Parameters<typeof workspaceContextLoader>[0];

function loaderArgs(workspaceId: string): LoaderArgs {
    const request = new Request(`${API_BASE_URL}/workspaces/${encodeURIComponent(workspaceId)}/sessions`);
    return {
        params: {workspaceId},
        request,
        url: new URL(request.url),
        pattern: '/workspaces/:workspaceId/sessions',
        context: undefined,
    };
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('loadSessionsList', () => {
    it('deduplicates the parallel loaders of one navigation and caches nothing', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({workspaceName: 'alpha', sessions: []}),
        ));
        vi.stubGlobal('fetch', fetchMock);

        // The workspace-context and session-list loaders of one navigation
        // share the request signal, so they share one endpoint call.
        const signal = new AbortController().signal;
        const first = loadSessionsList('ws-1', signal);
        const second = loadSessionsList('ws-1', signal);
        expect(first).toBe(second);
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock.mock.calls[0][0]).toBe(`${API_BASE_URL}/api/workspaces/ws-1/sessions`);

        await Promise.all([first, second]);

        // A later navigation (new signal) always refetches.
        await loadSessionsList('ws-1', new AbortController().signal);
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('keeps the current request when an older one settles late', async () => {
        const resolvers: ((response: Response) => void)[] = [];
        const fetchMock = vi.fn<typeof fetch>();
        fetchMock.mockImplementation(() => new Promise<Response>((resolve) => resolvers.push(resolve)));
        vi.stubGlobal('fetch', fetchMock);

        const firstSignal = new AbortController().signal;
        const secondSignal = new AbortController().signal;
        const first = loadSessionsList('ws-1', firstSignal);
        const second = loadSessionsList('ws-1', secondSignal);
        expect(fetchMock).toHaveBeenCalledTimes(2);

        resolvers[0](jsonResponse({workspaceName: 'alpha', sessions: []}));
        await first;

        // The settled older request must not clear the newer entry.
        expect(loadSessionsList('ws-1', secondSignal)).toBe(second);
        expect(fetchMock).toHaveBeenCalledTimes(2);

        resolvers[1](jsonResponse({workspaceName: 'alpha', sessions: []}));
        await second;
    });

    it('does not share requests between different workspaces', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({workspaceName: 'alpha', sessions: []}),
        ));
        vi.stubGlobal('fetch', fetchMock);

        const signal = new AbortController().signal;
        loadSessionsList('ws-1', signal);
        loadSessionsList('ws-2', signal);

        expect(fetchMock).toHaveBeenCalledTimes(2);
    });
});

describe('workspace resolution loaders', () => {
    it('resolves the workspace from the session list envelope', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({workspaceName: 'alpha', sessions: []}),
        ));
        vi.stubGlobal('fetch', fetchMock);

        const workspace = await workspaceContextLoader(loaderArgs('ws-1'));

        expect(workspace).toEqual({workspace: {id: 'ws-1', name: 'alpha'}});
        // One request: the session list carries the workspace name.
        expect(fetchMock.mock.calls[0][0]).toBe(`${API_BASE_URL}/api/workspaces/ws-1/sessions`);
    });

    it('rejects an unknown workspace without a second request', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({workspaceName: null, sessions: []}),
        ));
        vi.stubGlobal('fetch', fetchMock);

        // React Router passes the same Request to the parallel loaders of one
        // navigation; the shared signal makes them join one fetch, and both
        // see the null workspaceName and reject.
        const sharedRequest = new Request(`${API_BASE_URL}/workspaces/missing/sessions`);
        const base = loaderArgs('missing');
        const context = workspaceContextLoader({...base, request: sharedRequest});
        const list = sessionsLoader({...base, request: sharedRequest});

        await expect(context).rejects.toBeInstanceOf(WorkspaceNotFoundError);
        await expect(list).rejects.toBeInstanceOf(WorkspaceNotFoundError);
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['missing workspaceName', {sessions: []}],
        ['missing sessions array', {workspaceName: 'alpha'}],
        ['non-array sessions', {workspaceName: 'alpha', sessions: 'broken'}],
        ['malformed summary', {workspaceName: 'alpha', sessions: [{id: 'sess-1'}]}],
    ])('rejects a malformed envelope (%s) as a malformed response', async (_name, body) => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse(body),
        ));
        vi.stubGlobal('fetch', fetchMock);

        // Not an unknown workspace: the backend answered 200 with a body this
        // frontend cannot read, so the failure must stay retryable.
        await expect(workspaceContextLoader(loaderArgs('ws-1')))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', message: 'Malformed response body'});
    });

    it('keeps INVALID_REQUEST retryable instead of reporting a missing workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({code: 'INVALID_REQUEST', message: 'id has wrong format'}, 400),
        ));
        vi.stubGlobal('fetch', fetchMock);

        // Only the explicit WORKSPACE_NOT_FOUND code identifies a missing
        // workspace; INVALID_REQUEST is a different condition and propagates
        // so the boundary shows the real failure.
        await expect(workspaceContextLoader(loaderArgs('not-a-uuid')))
            .rejects.toMatchObject({name: 'ApiError', code: 'INVALID_REQUEST', status: 400});
    });

    it('treats an explicit WORKSPACE_NOT_FOUND code as an unknown workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({code: 'WORKSPACE_NOT_FOUND', message: 'no such workspace'}, 404),
        ));
        vi.stubGlobal('fetch', fetchMock);

        await expect(workspaceContextLoader(loaderArgs('ws-1')))
            .rejects.toBeInstanceOf(WorkspaceNotFoundError);
    });

    it('treats a null workspaceName (200) as an unknown workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({workspaceName: null, sessions: []}),
        ));
        vi.stubGlobal('fetch', fetchMock);

        // The list endpoint answers an unknown workspace with 200 + null, not 404.
        await expect(sessionsLoader(loaderArgs('ws-unknown')))
            .rejects.toBeInstanceOf(WorkspaceNotFoundError);
        await expect(workspaceContextLoader(loaderArgs('ws-unknown')))
            .rejects.toBeInstanceOf(WorkspaceNotFoundError);
    });

    it('rejects a missing workspace id in the URL as INVALID_REQUEST', async () => {
        const base = loaderArgs('ws-1');
        await expect(workspaceContextLoader({...base, params: {}}))
            .rejects.toMatchObject({name: 'ApiError', code: 'INVALID_REQUEST'});
        await expect(sessionsLoader({...base, params: {}}))
            .rejects.toMatchObject({name: 'ApiError', code: 'INVALID_REQUEST'});
    });

    it('keeps a server error retryable instead of reporting a missing workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({code: 'STORAGE_ERROR', message: 'database unavailable'}, 500),
        ));
        vi.stubGlobal('fetch', fetchMock);

        // A 500 is not evidence that the workspace is missing — the original
        // ApiError must survive so the boundary offers Retry.
        await expect(workspaceContextLoader(loaderArgs('ws-1')))
            .rejects.toMatchObject({name: 'ApiError', code: 'STORAGE_ERROR', status: 500});
    });

    it('keeps a network failure retryable instead of reporting a missing workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.reject(
            new TypeError('connection refused'),
        ));
        vi.stubGlobal('fetch', fetchMock);

        await expect(workspaceContextLoader(loaderArgs('ws-1')))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 0});
    });
});
