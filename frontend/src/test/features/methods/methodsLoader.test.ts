import {afterEach, describe, expect, it, vi} from 'vitest';
import {API_BASE_URL} from '@/lib/api/client.ts';
import type {CompiledMethodsStatistics} from '@/lib/api/types.ts';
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

function seedStatistics(overrides: Partial<CompiledMethodsStatistics> = {}): CompiledMethodsStatistics {
    return {
        compiledMemberCount: 2,
        compilationCount: 3,
        emittedCount: 2,
        failedCount: 1,
        staleCount: 0,
        compilersCount: {C2: 2},
        compilationKindsCount: {OSR: 1},
        levelsCount: {LEVEL_4: 2},
        nativeBytesKnown: 2048,
        ...overrides,
    };
}

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function fetchByEndpoint(
    page: unknown,
    statistics: CompiledMethodsStatistics = seedStatistics(),
    packages: unknown = {'java.lang': 5, 'com.demo': 2},
) {
    return vi.fn<typeof fetch>().mockImplementation(async (input) => {
        const pathname = String(input).split('?')[0];
        if (pathname.endsWith('/methods/statistics')) {
            return jsonResponse(statistics);
        }
        if (pathname.endsWith('/methods-packages')) {
            return jsonResponse(packages);
        }
        if (pathname.endsWith('/methods')) {
            return jsonResponse(page);
        }
        return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
    });
}

function callFor(fetchMock: ReturnType<typeof fetchByEndpoint>, suffix: string) {
    return fetchMock.mock.calls.find(([input]) => String(input).split('?')[0].endsWith(suffix));
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('methodsLoader', () => {
    it('fetches paginated methods, statistics, and packages with normalized filters', async () => {
        const response = pagedResponse({offset: 20});
        const statistics = seedStatistics({compiledMemberCount: 7});
        const fetchMock = fetchByEndpoint(response, statistics);
        vi.stubGlobal('fetch', fetchMock);

        const result = await methodsLoader(loaderArgs('?limit=20&offset=27&packageFilter=com.demo&search=run'));

        expect(result).toEqual({
            kind: 'report',
            report: response.data,
            pagination: response.pagination,
            statistics,
            packages: [
                {name: 'com.demo', count: 2},
                {name: 'java.lang', count: 5},
            ],
        });
        expect(fetchMock).toHaveBeenCalledTimes(3);

        const methodsCall = callFor(fetchMock, '/methods');
        expect(methodsCall).toBeDefined();
        const methodsUrl = new URL(String(methodsCall?.[0]));
        expect(methodsUrl.pathname).toBe('/api/workspaces/ws-1/sessions/sess-1/methods');
        expect(methodsUrl.searchParams.get('packageFilter')).toBe('com.demo');
        expect(methodsUrl.searchParams.get('search')).toBe('run');
        expect(methodsUrl.searchParams.get('limit')).toBe('20');
        expect(methodsUrl.searchParams.get('offset')).toBe('20');

        const statisticsCall = callFor(fetchMock, '/methods/statistics');
        expect(statisticsCall).toBeDefined();
        expect(String(statisticsCall?.[0]))
            .toBe(`${API_BASE_URL}/api/workspaces/ws-1/sessions/sess-1/methods/statistics`);

        const packagesCall = callFor(fetchMock, '/methods-packages');
        expect(packagesCall).toBeDefined();
        expect(String(packagesCall?.[0]))
            .toBe(`${API_BASE_URL}/api/workspaces/ws-1/sessions/sess-1/methods-packages`);

        for (const call of [methodsCall, statisticsCall, packagesCall]) {
            expect((call?.[1] as RequestInit).signal).toBeInstanceOf(AbortSignal);
        }
    });

    it('redirects an out-of-range offset to the last valid page without fetching statistics or packages', async () => {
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
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(callFor(fetchMock, '/methods')).toBeDefined();
        expect(callFor(fetchMock, '/methods/statistics')).toBeUndefined();
        expect(callFor(fetchMock, '/methods-packages')).toBeUndefined();
    });

    it('redirects an empty result with a nonzero offset to the first page without fetching statistics or packages', async () => {
        const fetchMock = fetchByEndpoint(pagedResponse({total: 0, totalPages: 0, offset: 20}));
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
        expect(callFor(fetchMock, '/methods')).toBeDefined();
        expect(callFor(fetchMock, '/methods/statistics')).toBeUndefined();
        expect(callFor(fetchMock, '/methods-packages')).toBeUndefined();
    });

    it('returns unavailable when a request reports the session report is unreadable', async () => {
        const fetchMock = fetchByEndpoint(pagedResponse());
        fetchMock.mockImplementation(async (input) => {
            const pathname = String(input).split('?')[0];
            if (pathname.endsWith('/methods/statistics')) {
                return jsonResponse({code: 'REPORT_READ_FAILED', message: 'report missing'}, 422);
            }
            if (pathname.endsWith('/methods-packages')) {
                return jsonResponse({'com.demo': 2});
            }
            if (pathname.endsWith('/methods')) {
                return jsonResponse(pagedResponse());
            }
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
        });
        vi.stubGlobal('fetch', fetchMock);

        await expect(methodsLoader(loaderArgs())).resolves.toEqual({kind: 'unavailable'});
    });

    it('propagates package request failures to the route error boundary', async () => {
        const fetchMock = fetchByEndpoint(pagedResponse());
        fetchMock.mockImplementation(async (input) => {
            const pathname = String(input).split('?')[0];
            if (pathname.endsWith('/methods/statistics')) {
                return jsonResponse(seedStatistics());
            }
            if (pathname.endsWith('/methods-packages')) {
                return jsonResponse({code: 'INTERNAL_ERROR', message: 'packages exploded'}, 500);
            }
            if (pathname.endsWith('/methods')) {
                return jsonResponse(pagedResponse());
            }
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
        });
        vi.stubGlobal('fetch', fetchMock);

        await expect(methodsLoader(loaderArgs())).rejects.toMatchObject({
            code: 'INTERNAL_ERROR',
            status: 500,
        });
    });
});
