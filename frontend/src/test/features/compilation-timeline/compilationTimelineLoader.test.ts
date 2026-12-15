import {afterEach, describe, expect, it, vi} from 'vitest';
import {API_BASE_URL} from '@/lib/api/client.ts';
import {compilationTimelineLoader} from '@/features/workbench/compilation-timeline/compilationTimelineLoader.ts';

const events = [{
    type: 'QUEUE',
    timestampSeconds: 0.125,
    compileId: '7',
    method: {
        methodId: 'method-1',
        methodName: 'run',
        signature: 'com.example.Worker',
        returnTypeName: 'void',
        paramTypeNames: [],
    },
    compiler: 'C2',
    compilationKind: 'OSR',
    level: 'LEVEL_4',
}] as const;

type LoaderArgs = Parameters<typeof compilationTimelineLoader>[0];

function loaderArgs(): LoaderArgs {
    const request = new Request(`${API_BASE_URL}/workspaces/ws-1/sessions/sess-1/compilation-timeline`);
    return {
        params: {workspaceId: 'ws-1', sessionId: 'sess-1'},
        request,
        url: new URL(request.url),
        pattern: '/workspaces/:workspaceId/sessions/:sessionId/compilation-timeline',
        context: undefined,
    };
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('compilationTimelineLoader', () => {
    it('loads timeline events for the session', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () => Response.json(events));
        vi.stubGlobal('fetch', fetchMock);

        const data = await compilationTimelineLoader(loaderArgs());

        expect(data).toEqual({kind: 'report', events});
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock.mock.calls.map(([url]) => new URL(String(url)).pathname)).toEqual([
            '/api/workspaces/ws-1/sessions/sess-1/compilation-timeline',
        ]);
    });

    it('returns the unavailable state when the persisted report cannot be read', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () =>
            Response.json({code: 'REPORT_READ_FAILED', message: 'report unavailable'}, {status: 500}));
        vi.stubGlobal('fetch', fetchMock);

        await expect(compilationTimelineLoader(loaderArgs())).resolves.toEqual({kind: 'unavailable'});
    });

    it('propagates other API failures to the route error boundary', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () =>
            Response.json({code: 'SESSION_NOT_FOUND', message: 'missing session'}, {status: 404}));
        vi.stubGlobal('fetch', fetchMock);

        await expect(compilationTimelineLoader(loaderArgs())).rejects.toMatchObject({
            code: 'SESSION_NOT_FOUND',
            status: 404,
        });
    });
});
