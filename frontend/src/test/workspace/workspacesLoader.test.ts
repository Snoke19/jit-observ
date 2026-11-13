import {afterEach, describe, expect, it, vi} from 'vitest';
import {API_BASE_URL} from '@/lib/api';
import {loadWorkspaceCollection} from '@/features/workspaces/workspacesLoader.ts';

function jsonResponse(data: unknown): Response {
    return new Response(JSON.stringify(data), {
        status: 200,
        headers: {'Content-Type': 'application/json'},
    });
}

describe('loadWorkspaceCollection', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
        vi.clearAllMocks();
    });

    it('keeps the current request when an older one settles late', async () => {
        const resolvers: ((response: Response) => void)[] = [];
        const fetchMock = vi.fn<typeof fetch>();
        fetchMock.mockImplementation(() => new Promise<Response>((resolve) => resolvers.push(resolve)));
        vi.stubGlobal('fetch', fetchMock);

        const firstSignal = new AbortController().signal;
        const secondSignal = new AbortController().signal;
        const first = loadWorkspaceCollection(firstSignal);
        const second = loadWorkspaceCollection(secondSignal);
        expect(fetchMock.mock.calls[0][0]).toBe(`${API_BASE_URL}/api/workspaces`);
        expect(fetchMock).toHaveBeenCalledTimes(2);

        resolvers[0](jsonResponse([]));
        await first;

        // The settled older request must not clear the newer entry.
        expect(loadWorkspaceCollection(secondSignal)).toBe(second);
        expect(fetchMock).toHaveBeenCalledTimes(2);

        resolvers[1](jsonResponse([]));
        await second;
    });
});
