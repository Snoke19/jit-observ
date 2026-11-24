import {afterEach, describe, expect, it, vi} from 'vitest';
import {sessionsLoader, WorkspaceNotFoundError,} from '@/features/sessions/sessionsLoader.ts';
import {API_BASE_URL} from "@/lib/api/client.ts";

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

type LoaderArgs = Parameters<typeof sessionsLoader>[0];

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

describe('sessionsLoader', () => {
    it('resolves the workspace and the session list from one request', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({
                workspaceName: 'alpha',
                sessions: [{id: 'sess-1', name: 'one', state: 'DONE', status: 'OK'}]
            }),
        ));
        vi.stubGlobal('fetch', fetchMock);

        const data = await sessionsLoader(loaderArgs('ws-1'));

        expect(data.workspace).toEqual({id: 'ws-1', name: 'alpha'});
        expect(data.sessions).toHaveLength(1);
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock.mock.calls[0][0]).toBe(`${API_BASE_URL}/api/workspaces/ws-1/sessions`);
    });

    it('treats a null workspaceName as an unknown workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({workspaceName: null, sessions: []}),
        ));
        vi.stubGlobal('fetch', fetchMock);

        await expect(sessionsLoader(loaderArgs('ws-1')))
            .rejects.toBeInstanceOf(WorkspaceNotFoundError);
    });

    it('treats an explicit WORKSPACE_NOT_FOUND code as an unknown workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({code: 'WORKSPACE_NOT_FOUND', message: 'no such workspace'}, 404),
        ));
        vi.stubGlobal('fetch', fetchMock);

        await expect(sessionsLoader(loaderArgs('ws-1')))
            .rejects.toBeInstanceOf(WorkspaceNotFoundError);
    });

    it('keeps INVALID_REQUEST retryable instead of reporting a missing workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({code: 'INVALID_REQUEST', message: 'id has wrong format'}, 400),
        ));
        vi.stubGlobal('fetch', fetchMock);

        await expect(sessionsLoader(loaderArgs('not-a-uuid')))
            .rejects.toMatchObject({name: 'ApiError', code: 'INVALID_REQUEST', status: 400});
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
        await expect(sessionsLoader(loaderArgs('ws-1')))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', message: 'Malformed response body'});
    });

    it('keeps a server error retryable instead of reporting a missing workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.resolve(
            jsonResponse({code: 'STORAGE_ERROR', message: 'database unavailable'}, 500),
        ));
        vi.stubGlobal('fetch', fetchMock);

        await expect(sessionsLoader(loaderArgs('ws-1')))
            .rejects.toMatchObject({name: 'ApiError', code: 'STORAGE_ERROR', status: 500});
    });

    it('keeps a network failure retryable instead of reporting a missing workspace', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(() => Promise.reject(
            new TypeError('connection refused'),
        ));
        vi.stubGlobal('fetch', fetchMock);

        await expect(sessionsLoader(loaderArgs('ws-1')))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 0});
    });

    it('rejects a missing workspace id in the URL as INVALID_REQUEST', async () => {
        const base = loaderArgs('ws-1');
        await expect(sessionsLoader({...base, params: {}}))
            .rejects.toMatchObject({name: 'ApiError', code: 'INVALID_REQUEST'});
    });
});
