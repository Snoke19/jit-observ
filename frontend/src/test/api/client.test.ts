import {afterEach, expect, it, vi} from 'vitest';
import {z} from 'zod';
import {apiFetch, NoContentSchema} from '@/lib/api/client.ts';
import {CompiledMethodSchema, SessionListResponseSchema, WorkspaceSummaryArraySchema} from '@/lib/api/types.ts';

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

it.each(['fetch', 'success body', 'error body'])('preserves cancellation during %s', async phase => {
    const controller = new AbortController();
    const reason = new Error('navigation');

    function abort(): never {
        controller.abort(reason);
        throw reason;
    }

    vi.stubGlobal('fetch', async () => phase === 'fetch' ? abort() : {
        ok: phase === 'success body', status: phase === 'success body' ? 200 : 400,
        json: async () => abort(),
    });
    await expect(apiFetch('/test', z.string(), {signal: controller.signal})).rejects.toBe(reason);
});

it('only accepts a 204 when the schema permits undefined', async () => {
    vi.stubGlobal('fetch', async () => new Response(null, {status: 204}));
    vi.spyOn(console, 'error').mockImplementation(() => {
    });
    await expect(apiFetch('/test', NoContentSchema)).resolves.toBeUndefined();
    await expect(apiFetch('/test', z.string())).rejects.toMatchObject({code: 'INTERNAL_ERROR', status: 204});
});

it('reports the nested field while retaining HTTP status', async () => {
    vi.stubGlobal('fetch', async () => Response.json([{
        id: '1',
        name: 'test',
        description: null,
        createdAt: 'today',
        sessionCount: 'two'
    }]));
    const log = vi.spyOn(console, 'error').mockImplementation(() => {
    });
    await expect(apiFetch('/test', WorkspaceSummaryArraySchema)).rejects.toMatchObject({
        status: 200,
        message: 'Malformed response body'
    });
    expect(log).toHaveBeenCalledWith(expect.stringContaining('[0].sessionCount'));
});

it('accepts a queued method with one compiler/kind pair and no emitted compiler', () => {
    const row = {
        methodId: 'method-3', compileId: '3', signature: null, methodName: 'queued', returnTypeName: 'void',
        paramTypeNames: [], stale: false, lastCompiler: null,
        lastCompilationKind: null, lastLevel: 'LEVEL_1', iicount: 100, nativeSize: null,
        queuedMillis: 300, compileStartMillis: null, methodEmitMillis: null, totalCompiles: 1,
        compilerCounts: [{compiler: null, compilationKind: null}]
    };
    expect(CompiledMethodSchema.parse(row)).toEqual(row);
});

it('accepts a method whose last compilation carries no tier', () => {
    const row = {
        methodId: 'method-stale', compileId: null, signature: null, methodName: 'stale', returnTypeName: 'void',
        paramTypeNames: ['int'], stale: false, lastCompiler: null,
        lastCompilationKind: null, lastLevel: null, iicount: null, nativeSize: null,
        queuedMillis: null, compileStartMillis: null, methodEmitMillis: null,
        totalCompiles: 1, compilerCounts: [{compiler: null, compilationKind: null}]
    };
    expect(CompiledMethodSchema.parse(row)).toEqual(row);
});

it('accepts a legacy session summary with null name, null status and unknown workspace', () => {
    const list = {
        workspaceName: null,
        sessions: [{id: '1', name: null, state: 'PENDING', status: null}]
    };
    expect(SessionListResponseSchema.parse(list)).toEqual(list);
});

it('maps a non-spec error body to INTERNAL_ERROR with the HTTP status', async () => {
    vi.stubGlobal('fetch', async () => new Response('<html lang="en">Bad Gateway</html>', {status: 502}));
    const log = vi.spyOn(console, 'error').mockImplementation(() => {
    });
    await expect(apiFetch('/test', z.string())).rejects.toMatchObject({
        code: 'INTERNAL_ERROR', status: 502, message: 'Request failed with status 502'
    });
    expect(log).toHaveBeenCalledWith(expect.stringContaining('Invalid API error body'));
});

it('maps an unknown error code to INTERNAL_ERROR and keeps the message', async () => {
    vi.stubGlobal('fetch', async () => Response.json({code: 'SOMETHING_ELSE', message: 'boom'}, {status: 503}));
    vi.spyOn(console, 'error').mockImplementation(() => {
    });
    await expect(apiFetch('/test', z.string())).rejects.toMatchObject({
        code: 'INTERNAL_ERROR', status: 503, message: 'boom'
    });
});
