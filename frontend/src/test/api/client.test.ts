import {afterEach, expect, it, vi} from 'vitest';
import {z} from 'zod';
import {apiFetch, NoContentSchema} from '@/lib/api/client.ts';
import {CompiledMethodSchema, SessionListResponseSchema, WorkspaceSummaryArraySchema} from '@/lib/api/types.ts';
import {getCompiledMethod} from '@/lib/api/methods.ts';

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
        paramTypeNames: [], lastCompiler: null,
        lastCompilationKind: null, lastLevel: 'LEVEL_1', iicount: 100, nativeSize: null,
        queuedSeconds: 0.3, compileStartSeconds: null, methodEmitSeconds: null, totalCompiles: 1,
        compilerCounts: [{compiler: null, compilationKind: null}]
    };
    expect(CompiledMethodSchema.parse(row)).toEqual(row);
});

it('accepts a method whose last compilation carries no tier', () => {
    const row = {
        methodId: 'method-stale', compileId: null, signature: null, methodName: 'stale', returnTypeName: 'void',
        paramTypeNames: ['int'], lastCompiler: null,
        lastCompilationKind: null, lastLevel: null, iicount: null, nativeSize: null,
        queuedSeconds: null, compileStartSeconds: null, methodEmitSeconds: null,
        totalCompiles: 1, compilerCounts: [{compiler: null, compilationKind: null}]
    };
    expect(CompiledMethodSchema.parse(row)).toEqual(row);
});

it('fetches a compiled method by id and validates its timeline', async () => {
    const method = {
        uuid: 'method-1',
        methodName: 'run',
        signature: 'com.demo.Worker',
        returnTypeName: 'void',
        paramTypeNames: [],
        compilationTimelineEntries: [{
            compileId: '42', failureReason: null, failed: false, stale: false, compiler: 'C2',
            compilationKind: null, level: 'LEVEL_4', queuedSeconds: 1,
            compileStartSeconds: 1.5, methodEmitSeconds: 2, iicount: 1000, nativeSize: 64,
        }],
    };
    const fetch = vi.fn(async () => Response.json(method));
    vi.stubGlobal('fetch', fetch);
    const controller = new AbortController();

    await expect(getCompiledMethod('ws/1', 'session 1', 'method/1', controller.signal)).resolves.toEqual(method);
    expect(fetch).toHaveBeenCalledWith(
        'http://localhost:8080/api/workspaces/ws%2F1/sessions/session%201/methods/method%2F1',
        expect.objectContaining({signal: controller.signal}),
    );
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
