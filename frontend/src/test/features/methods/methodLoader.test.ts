import {afterEach, describe, expect, it, vi} from 'vitest';
import {API_BASE_URL} from '@/lib/api/client.ts';
import {methodLoader} from '@/features/workbench/methods/details/methodLoader.ts';

const methodResponse = {
    methodId: 'method-1',
    methodName: 'run',
    signature: 'example.Foo',
    returnTypeName: 'void',
    paramTypeNames: ['int'],
    modifiers: null,
    constructor: false,
    bytecodeSizeBytes: null,
    bytecodeInstructionCount: null,
    exceptionHandlerCount: null,
    lineTableEntryCount: null,
    firstSourceLine: null,
    lastSourceLine: null,
    compilationTimelineEntries: [],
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
    it('requests the method identified by route params and returns its parsed response', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(methodResponse));
        vi.stubGlobal('fetch', fetchMock);
        const args = loaderArgs('ws-1', 'sess-1', 'method-1');

        const data = await methodLoader(args);

        expect(data).toEqual({method: methodResponse});
        expect(fetchMock).toHaveBeenCalledTimes(1);
        const call = fetchMock.mock.calls[0];
        expect(call).toBeDefined();
        const [url, init] = call!;
        expect(url).toBe(`${API_BASE_URL}/api/workspaces/ws-1/sessions/sess-1/methods/method-1`);
        expect(init?.signal).toBe(args.request.signal);
    });
});
