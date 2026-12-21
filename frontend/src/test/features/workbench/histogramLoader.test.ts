import {afterEach, describe, expect, it, vi} from 'vitest';
import {API_BASE_URL} from '@/lib/api/client.ts';
import {histogramLoader, parseHistogramType} from '@/features/workbench/histogram/histogramLoader.ts';

const compilationTimesData = [
    {value: 0.001, count: 3},
    {value: 0.004, count: 1},
];

const bytecodeData = [
    {value: 128, count: 4},
];

const nativeData = [
    {value: 2048, count: 2},
];

type LoaderArgs = Parameters<typeof histogramLoader>[0];

function loaderArgs(search = ''): LoaderArgs {
    const request = new Request(`${API_BASE_URL}/workspaces/ws-1/sessions/sess-1/histogram${search}`);
    return {
        params: {workspaceId: 'ws-1', sessionId: 'sess-1'},
        request,
        url: new URL(request.url),
        pattern: '/workspaces/:workspaceId/sessions/:sessionId/histogram',
        context: undefined,
    };
}

function stubFetch(body: unknown) {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(body));
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

function requestedUrl(fetchMock: ReturnType<typeof stubFetch>, call = 0): string {
    const url = new URL(String(fetchMock.mock.calls[call][0]));
    return `${url.pathname}${url.search}`;
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('histogramLoader', () => {
    it('loads compilation times histogram by default', async () => {
        const fetchMock = stubFetch(compilationTimesData);

        const result = await histogramLoader(loaderArgs());

        expect(result).toEqual({histogramType: 'compilation-times', data: compilationTimesData});
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(requestedUrl(fetchMock)).toBe('/api/workspaces/ws-1/sessions/sess-1/histogram/compilation-times');
    });

    it('loads only the selected histogram type', async () => {
        const fetchMock = stubFetch(bytecodeData);

        const result = await histogramLoader(loaderArgs('?type=bytecode-size'));

        expect(result).toEqual({histogramType: 'bytecode-size', data: bytecodeData});
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(requestedUrl(fetchMock)).toBe('/api/workspaces/ws-1/sessions/sess-1/histogram/bytecode-size');
    });

    it('loads the native size histogram for its type param', async () => {
        const fetchMock = stubFetch(nativeData);

        const result = await histogramLoader(loaderArgs('?type=nativecode-size'));

        expect(result).toEqual({histogramType: 'nativecode-size', data: nativeData});
        expect(requestedUrl(fetchMock)).toBe('/api/workspaces/ws-1/sessions/sess-1/histogram/nativecode-size');
    });

    it('falls back to the default histogram for an unknown type param', async () => {
        const fetchMock = stubFetch(compilationTimesData);

        const result = await histogramLoader(loaderArgs('?type=nonsense'));

        expect(result).toEqual({histogramType: 'compilation-times', data: compilationTimesData});
        expect(requestedUrl(fetchMock)).toBe('/api/workspaces/ws-1/sessions/sess-1/histogram/compilation-times');
    });

    it('ignores legacy binCount search params and sends no query', async () => {
        const fetchMock = stubFetch(compilationTimesData);

        await histogramLoader(loaderArgs('?binCount=15'));

        expect(requestedUrl(fetchMock)).toBe('/api/workspaces/ws-1/sessions/sess-1/histogram/compilation-times');

        const bytecodeFetch = stubFetch(bytecodeData);
        await histogramLoader(loaderArgs('?type=bytecode-size&binCount=100'));
        expect(requestedUrl(bytecodeFetch)).toBe('/api/workspaces/ws-1/sessions/sess-1/histogram/bytecode-size');
    });

    it('propagates session-not-found to the route error boundary', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
            Response.json({code: 'SESSION_NOT_FOUND', message: 'missing session'}, {status: 404}),
        );
        vi.stubGlobal('fetch', fetchMock);

        await expect(histogramLoader(loaderArgs())).rejects.toMatchObject({
            code: 'SESSION_NOT_FOUND',
            status: 404,
        });
    });

    it('throws INVALID_REQUEST when the route is missing an id', async () => {
        const args = loaderArgs();
        await expect(histogramLoader({...args, params: {workspaceId: 'ws-1'}})).rejects.toMatchObject({
            code: 'INVALID_REQUEST',
            status: 400,
        });
    });
});

describe('parseHistogramType', () => {
    it('defaults absent or unknown values to compilation times', () => {
        expect(parseHistogramType(null)).toBe('compilation-times');
        expect(parseHistogramType('compilation-times')).toBe('compilation-times');
        expect(parseHistogramType('nonsense')).toBe('compilation-times');
    });

    it('keeps the other known types', () => {
        expect(parseHistogramType('bytecode-size')).toBe('bytecode-size');
        expect(parseHistogramType('nativecode-size')).toBe('nativecode-size');
    });
});
