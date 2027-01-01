import {afterEach, describe, expect, it, vi} from 'vitest';
import {API_BASE_URL} from '@/lib/api/client.ts';
import {methodsLoader} from '@/features/workbench/methods/methodsLoader.ts';

type LoaderArgs = Parameters<typeof methodsLoader>[0];

function loaderArgs(search = ''): LoaderArgs {
    const request = new Request(
        `${API_BASE_URL}/workspaces/ws-1/sessions/sess-1/methods${search}`,
    );
    return {
        params: {workspaceId: 'ws-1', sessionId: 'sess-1'},
        request,
        url: new URL(request.url),
        pattern: '/workspaces/:workspaceId/sessions/:sessionId/methods',
        context: undefined,
    };
}

function pagedResponse(overrides: {
    total?: number;
    totalPages?: number;
    limit?: number;
    offset?: number;
} = {}) {
    const {total = 35, totalPages = 4, limit = 10, offset = 0} = overrides;
    return {
        data: {
            methods: [],
        },
        pagination: {
            limit,
            offset,
            total,
            totalPages,
            hasNext: offset + limit < total,
            hasPrevious: offset > 0,
        },
    };
}

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function methodsFetchMock(page: unknown) {
    return vi.fn<typeof fetch>().mockImplementation(async (input) => {
        const pathname = String(input).split('?')[0];
        if (pathname.endsWith('/methods')) {
            return jsonResponse(page);
        }
        return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
    });
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('methodsLoader', () => {
    it('loads the paginated methods report with normalized filters and pagination', async () => {
        const response = pagedResponse({offset: 20});
        const fetchMock = methodsFetchMock(response);
        vi.stubGlobal('fetch', fetchMock);

        const args = loaderArgs('?limit=20&offset=27&packageFilter=com.demo&search=run&sort=level&direction=desc');
        const result = await methodsLoader(args);

        expect(result).toEqual({
            report: response.data,
            pagination: response.pagination,
        });
        expect(fetchMock).toHaveBeenCalledTimes(1);

        const [input, init] = fetchMock.mock.calls[0];
        const url = new URL(String(input));
        expect(url.pathname).toBe('/api/workspaces/ws-1/sessions/sess-1/methods');
        expect(url.searchParams.get('packageFilter')).toBe('com.demo');
        expect(url.searchParams.get('search')).toBe('run');
        expect(url.searchParams.get('limit')).toBe('20');
        // offset is normalized to a page boundary: floor(27 / 20) * 20
        expect(url.searchParams.get('offset')).toBe('20');
        expect(url.searchParams.get('sort')).toBe('level');
        expect(url.searchParams.get('direction')).toBe('desc');

        // The loader forwards the navigation's cancellation signal.
        expect((init as RequestInit).signal).toBe(args.request.signal);
    });

    it('applies default pagination when limit and offset are not set', async () => {
        const response = pagedResponse();
        const fetchMock = methodsFetchMock(response);
        vi.stubGlobal('fetch', fetchMock);

        await methodsLoader(loaderArgs());

        const [input] = fetchMock.mock.calls[0];
        const url = new URL(String(input));
        expect(url.searchParams.get('packageFilter')).toBeNull();
        expect(url.searchParams.get('search')).toBeNull();
        expect(url.searchParams.get('limit')).toBe('10');
        expect(url.searchParams.get('offset')).toBe('0');
        expect(url.searchParams.get('sort')).toBeNull();
        expect(url.searchParams.get('direction')).toBeNull();
    });

    it('sanitizes an unknown sort key and defaults a missing direction to ascending', async () => {
        const fetchMock = methodsFetchMock(pagedResponse());
        vi.stubGlobal('fetch', fetchMock);

        await methodsLoader(loaderArgs('?sort=unknown&direction=desc'));
        let url = new URL(String(fetchMock.mock.calls[0][0]));
        expect(url.searchParams.get('sort')).toBeNull();
        expect(url.searchParams.get('direction')).toBeNull();

        await methodsLoader(loaderArgs('?sort=iicount&direction=sideways'));
        url = new URL(String(fetchMock.mock.calls[1][0]));
        expect(url.searchParams.get('sort')).toBe('iicount');
        expect(url.searchParams.get('direction')).toBe('asc');
    });

    it('redirects an out-of-range offset to the last valid page', async () => {
        const fetchMock = methodsFetchMock(pagedResponse({total: 35, totalPages: 4}));
        vi.stubGlobal('fetch', fetchMock);

        let thrown: unknown;
        try {
            await methodsLoader(loaderArgs('?limit=10&offset=50&search=run'));
        } catch (error) {
            thrown = error;
        }

        expect(thrown).toBeInstanceOf(Response);
        const response = thrown as Response;
        expect(response.status).toBe(302);
        expect(response.headers.get('Location'))
            .toBe('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=30&search=run');
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('redirects an empty result with a nonzero offset to the first page', async () => {
        const fetchMock = methodsFetchMock(pagedResponse({total: 0, totalPages: 0}));
        vi.stubGlobal('fetch', fetchMock);

        let thrown: unknown;
        try {
            await methodsLoader(loaderArgs('?limit=10&offset=20&search=run'));
        } catch (error) {
            thrown = error;
        }

        expect(thrown).toBeInstanceOf(Response);
        const response = thrown as Response;
        expect(response.status).toBe(302);
        expect(response.headers.get('Location'))
            .toBe('/workspaces/ws-1/sessions/sess-1/methods?limit=10&search=run');
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('propagates API errors to the route error boundary', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(
            jsonResponse({code: 'INTERNAL_ERROR', message: 'methods exploded'}, 500),
        );
        vi.stubGlobal('fetch', fetchMock);

        await expect(methodsLoader(loaderArgs())).rejects.toMatchObject({
            code: 'INTERNAL_ERROR',
            status: 500,
        });
    });

    it('rejects when the session params are missing', async () => {
        const request = new Request(`${API_BASE_URL}/workspaces/ws-1/sessions/sess-1/methods`);

        await expect(methodsLoader({params: {}, request} as LoaderArgs)).rejects.toMatchObject({
            code: 'INVALID_REQUEST',
            status: 400,
        });
    });
});
