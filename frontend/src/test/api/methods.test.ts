import {afterEach, describe, expect, it, vi} from 'vitest';
import {
    getCompiledMethod,
    getCompiledMethods,
    getMethodBytecodeMetrics,
    getMethodOptions,
    getMethodsStatistics,
} from '@/lib/api/methods.ts';

const methodResponse = {
    methodId: 'method-1',
    methodName: 'run',
    signature: null,
    returnTypeName: 'void',
    paramTypeNames: null,
    modifiers: null,
    constructor: false,
    compilationTimelineEntries: [{
        compileId: '2',
        failureReason: null,
        taskFailed: false,
        queued: {
            attributes: {iicount: '42'},
            stampMillis: 1250,
            level: 'LEVEL_4',
            additionalTags: [],
        },
        task: {
            attributes: {bytes: '60', count: '42', backedge_count: '0'},
            stampMillis: 1500,
            compiler: 'C2',
            level: 'LEVEL_4',
            compilationKind: 'OSR',
            uncommonTraps: [],
            additionalTags: [],
        },
        taskDone: {
            attributes: {success: '1', nmsize: '512'},
            stampMillis: null,
            additionalTags: [],
        },
        nmethod: {
            attributes: {},
            stampMillis: 1750,
            compiler: 'C2',
            level: 'LEVEL_4',
            compilationKind: 'OSR',
            additionalTags: [],
        },
    }, {
        compileId: null,
        failureReason: 'stale task',
        taskFailed: true,
        queued: null,
        task: null,
        taskDone: null,
        nmethod: null,
    }],
};

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('getCompiledMethod', () => {
    it('rejects a response with an invalid required field', async () => {
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            ...methodResponse,
            methodName: 42,
        })));
        vi.spyOn(console, 'error').mockImplementation(() => {
        });

        await expect(getCompiledMethod('ws-1', 'sess-1', 'method-1'))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 200});
    });
});

describe('getMethodBytecodeMetrics', () => {
    it('reads on-demand bytecode metrics from the dedicated endpoint', async () => {
        const metrics = {
            sizeBytes: 21,
            instructionCount: 8,
            exceptionHandlerCount: 0,
            lineTableEntryCount: 4,
            firstSourceLine: 42,
            lastSourceLine: 48,
        };
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(metrics));
        vi.stubGlobal('fetch', fetchMock);
        const controller = new AbortController();

        await expect(getMethodBytecodeMetrics('ws-1', 'sess-1', 'method-1', controller.signal))
            .resolves.toEqual(metrics);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/method-1/bytecode-stat',
            expect.objectContaining({signal: controller.signal}),
        );
    });

    it('rejects a response with an invalid required field', async () => {
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            sizeBytes: '21',
            instructionCount: null,
            exceptionHandlerCount: null,
            lineTableEntryCount: null,
            firstSourceLine: null,
            lastSourceLine: null,
        })));
        vi.spyOn(console, 'error').mockImplementation(() => {
        });

        await expect(getMethodBytecodeMetrics('ws-1', 'sess-1', 'method-1'))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 200});
    });
});

describe('getCompiledMethods', () => {
    it('reads the paged report and sends filter, pagination and sort parameters', async () => {
        const response = {
            data: {
                methods: [],
            },
            pagination: {
                limit: 25,
                offset: 50,
                total: 60,
                totalPages: 3,
                hasNext: true,
                hasPrevious: true,
            },
        };
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(response));
        vi.stubGlobal('fetch', fetchMock);

        await expect(
            getCompiledMethods('ws-1', 'sess-1', undefined, 'com.demo', 'run', 25, 50, 'iicount', 'desc'),
        ).resolves.toEqual(response);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods?packageFilter=com.demo&search=run&limit=25&offset=50&sort=iicount&direction=desc',
            expect.anything(),
        );
    });
});

describe('getMethodsStatistics', () => {
    it('reads session-wide statistics from the dedicated endpoint', async () => {
        const response = {
            compiledMemberCount: 1,
            compilationCount: 2,
            emittedCount: 1,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {C1: 1},
            compilationKindsCount: {},
            levelsCount: {LEVEL_3: 1},
            nativeBytesKnown: 1234,
        };
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(response));
        vi.stubGlobal('fetch', fetchMock);

        await expect(getMethodsStatistics('ws-1', 'sess-1')).resolves.toEqual(response);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/statistics',
            expect.anything(),
        );
    });

    it('rejects a response with an invalid required field', async () => {
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            compiledMemberCount: '1',
            compilationCount: 0,
            emittedCount: 0,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {},
            compilationKindsCount: {},
            levelsCount: {},
            nativeBytesKnown: 0,
        })));
        vi.spyOn(console, 'error').mockImplementation(() => {
        });

        await expect(getMethodsStatistics('ws-1', 'sess-1'))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 200});
    });
});

describe('getMethodOptions', () => {
    const page = {
        data: [{
            methodId: 'method-1',
            methodName: 'run',
            signature: 'com.demo.Test',
            returnTypeName: null,
            paramTypeNames: null,
        }],
        pagination: {
            limit: 25,
            offset: 50,
            total: 60,
            totalPages: 3,
            hasNext: true,
            hasPrevious: true,
        },
    };

    it('reads the page and sends search and pagination parameters', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(page));
        vi.stubGlobal('fetch', fetchMock);
        const controller = new AbortController();

        await expect(getMethodOptions('ws-1', 'sess-1', controller.signal, ' Beta ', 25, 50))
            .resolves.toEqual(page);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/options?search=Beta&limit=25&offset=50',
            expect.objectContaining({signal: controller.signal}),
        );
    });

    it('omits the search parameter for a blank search', async () => {
        const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(page));
        vi.stubGlobal('fetch', fetchMock);

        await getMethodOptions('ws-1', 'sess-1', undefined, '   ', 50, 0);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/options?limit=50&offset=0',
            expect.anything(),
        );
    });

    it('rejects a response with an invalid required field', async () => {
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            ...page,
            data: [{
                methodId: 'method-1',
                methodName: 42,
                signature: null,
                returnTypeName: null,
                paramTypeNames: null,
            }],
        })));
        vi.spyOn(console, 'error').mockImplementation(() => {
        });

        await expect(getMethodOptions('ws-1', 'sess-1'))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 200});
    });

    it('rejects the legacy plain-array response shape', async () => {
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockResolvedValue(Response.json(page.data)));
        vi.spyOn(console, 'error').mockImplementation(() => {
        });

        await expect(getMethodOptions('ws-1', 'sess-1'))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 200});
    });
});
