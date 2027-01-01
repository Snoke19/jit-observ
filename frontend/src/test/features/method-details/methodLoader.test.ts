import {afterEach, describe, expect, it, vi} from 'vitest';
import {API_BASE_URL} from '@/lib/api/client.ts';
import {methodLoader} from '@/features/workbench/method-details/methodLoader.ts';

const methodResponse = {
    methodId: 'method-1',
    methodName: 'run',
    signature: 'example.Foo',
    returnTypeName: 'void',
    paramTypeNames: ['int'],
    modifiers: null,
    constructor: false,
    compilationTimelineEntries: [],
};

const bytecodeMetricsResponse = {
    sizeBytes: 21,
    instructionCount: 8,
    exceptionHandlerCount: null,
    lineTableEntryCount: null,
    firstSourceLine: null,
    lastSourceLine: null,
};

type LoaderArgs = Parameters<typeof methodLoader>[0];

function loaderArgs(workspaceId: string, sessionId: string, methodId: string): LoaderArgs {
    const request = new Request(`${API_BASE_URL}/workspaces/${workspaceId}/sessions/${sessionId}/methods/${methodId}`);
    return {
        params: {workspaceId, sessionId, methodId},
        request,
        url: new URL(request.url),
        pattern: '/workspaces/:workspaceId/sessions/:sessionId/methods/:methodId',
        context: undefined,
    };
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('methodLoader', () => {
    it('requests the method and its on-demand bytecode metrics for the route params', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockImplementation(async (input) => {
            const url = String(input);
            return Response.json(url.endsWith('/bytecode-stat') ? bytecodeMetricsResponse : methodResponse);
        });
        vi.stubGlobal('fetch', fetchMock);
        const args = loaderArgs('ws-1', 'sess-1', 'method-1');

        const data = await methodLoader(args);

        expect(data).toEqual({method: methodResponse, bytecodeMetrics: bytecodeMetricsResponse});
        expect(fetchMock).toHaveBeenCalledTimes(2);
        for (const [url, init] of fetchMock.mock.calls) {
            expect(String(url)).toMatch(new RegExp(`^${API_BASE_URL}/api/workspaces/ws-1/sessions/sess-1/methods/method-1`));
            expect(init?.signal).toBe(args.request.signal);
        }
        expect(fetchMock.mock.calls.some(([url]) =>
            String(url).endsWith('/methods/method-1/bytecode-stat'))).toBe(true);
    });
});
