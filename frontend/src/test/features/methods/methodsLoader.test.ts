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

function statisticsResponse() {
    return {
        compiledMemberCount: 4,
        compilationCount: 7,
        emittedCount: 5,
        failedCount: 1,
        staleCount: 0,
        compilersCount: {C2: 4},
        compilationKindsCount: {OSR: 2},
        levelsCount: {LEVEL_4: 4},
        nativeBytesKnown: 4096,
    };
}

function fetchByEndpoint(page: unknown, statistics = statisticsResponse()) {
    return vi.fn<typeof fetch>().mockImplementation(async (input) => {
        const url = String(input);
        if (url.endsWith('/methods/statistics')) {
            return Response.json(statistics);
        }
        return Response.json(page);
    });
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('methodsLoader', () => {
    it('sends normalized pagination filters and loads statistics independently', async () => {
        const response = pagedResponse({offset: 20});
        const statistics = statisticsResponse();
        const fetchMock = fetchByEndpoint(response, statistics);
        vi.stubGlobal('fetch', fetchMock);

        const result = await methodsLoader(loaderArgs('?limit=20&offset=27&packageFilter=com.demo&search=run'));

        expect(result).toEqual({
            kind: 'report',
            report: response.data,
            pagination: response.pagination,
            statistics,
        });
        const methodsUrl = String(fetchMock.mock.calls[0]?.[0]);
        expect(methodsUrl).toContain('/api/workspaces/ws-1/sessions/sess-1/methods?');
        expect(new URL(methodsUrl).searchParams.get('packageFilter')).toBe('com.demo');
        expect(new URL(methodsUrl).searchParams.get('search')).toBe('run');
        expect(new URL(methodsUrl).searchParams.get('limit')).toBe('20');
        expect(new URL(methodsUrl).searchParams.get('offset')).toBe('20');

        const statisticsUrl = String(fetchMock.mock.calls[1]?.[0]);
        expect(statisticsUrl).toBe('http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/statistics');
        expect((fetchMock.mock.calls[1]?.[1] as RequestInit).signal).toBeInstanceOf(AbortSignal);
    });

    it('redirects an out-of-range offset to the last valid page', async () => {
        const fetchMock = fetchByEndpoint(pagedResponse({offset: 50}));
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
    });
});
