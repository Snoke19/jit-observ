import {afterEach, describe, expect, it, vi} from 'vitest';
import {getCompiledMethod} from '@/lib/api/methods.ts';

const methodResponse = {
    methodId: 'method-1',
    methodName: 'run',
    signature: null,
    returnTypeName: 'void',
    paramTypeNames: null,
    modifiers: null,
    constructor: false,
    bytecodeSizeBytes: null,
    bytecodeInstructionCount: null,
    exceptionHandlerCount: null,
    lineTableEntryCount: null,
    firstSourceLine: null,
    lastSourceLine: null,
    compilationTimelineEntries: [{
        compileId: '2',
        failureReason: null,
        taskFailed: false,
        stale: false,
        emitted: true,
        queued: {
            attributes: {iicount: '42'},
            stampSeconds: 1.25,
            level: 'LEVEL_4',
        },
        task: {
            attributes: {bytes: '60', count: '42', backedge_count: '0'},
            stampSeconds: 1.5,
            compiler: 'C2',
            level: 'LEVEL_4',
            compilationKind: 'OSR',
        },
        taskDone: {
            attributes: {success: '1', nmsize: '512'},
        },
        nmethod: {
            attributes: {},
            stampSeconds: 1.75,
            compiler: 'C2',
            level: 'LEVEL_4',
            compilationKind: 'OSR',
        },
    }, {
        compileId: null,
        failureReason: 'stale task',
        taskFailed: true,
        stale: true,
        emitted: false,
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
