import {describe, expect, it} from 'vitest';
import {
    CompilationTimelineEntrySchema,
    CompilationTimelineEventArraySchema,
    CompiledMethodsReportSchema,
    CompiledMethodsStatisticsSchema,
} from '@/lib/api/types.ts';

describe('CompiledMethodsReportSchema', () => {
    it('accepts the paginated methods payload without session aggregates', () => {
        const result = CompiledMethodsReportSchema.safeParse({
            methods: [],
        });

        expect(result.success).toBe(true);
    });

    it('accepts missing method type metadata', () => {
        const result = CompiledMethodsReportSchema.safeParse({
            methods: [{
                methodId: 'method-unknown',
                compileId: null,
                signature: null,
                methodName: 'unknown',
                returnTypeName: null,
                paramTypeNames: null,
                lastCompiler: null,
                lastCompilationKind: null,
                lastLevel: null,
                iicount: null,
                nativeSize: null,
                queuedSeconds: null,
                compileStartSeconds: null,
                methodEmitSeconds: null,
                totalCompiles: 0,
                compilerCounts: [],
            }],
        });

        expect(result.success).toBe(true);
    });
});

describe('CompiledMethodsStatisticsSchema', () => {
    it('accepts sparse enum-keyed compilation counts', () => {
        const result = CompiledMethodsStatisticsSchema.safeParse({
            compiledMemberCount: 1,
            compilationCount: 1,
            emittedCount: 1,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {C2: 1},
            compilationKindsCount: {},
            levelsCount: {LEVEL_4: 1},
            nativeBytesKnown: 128,
        });

        expect(result.success).toBe(true);
    });

    it('rejects unknown enum keys in compilation counts', () => {
        const result = CompiledMethodsStatisticsSchema.safeParse({
            compiledMemberCount: 0,
            compilationCount: 0,
            emittedCount: 0,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {GRAAL: 1},
            compilationKindsCount: {},
            levelsCount: {},
            nativeBytesKnown: 0,
        });

        expect(result.success).toBe(false);
    });
});

describe('CompilationTimelineEntrySchema', () => {
    const base = {
        compileId: '1',
        failureReason: null,
        taskFailed: false,
        stale: false,
        queued: null,
        task: null,
        taskDone: null,
        nmethod: null,
    };

    it('accepts stage-specific nested lifecycle objects', () => {
        const result = CompilationTimelineEntrySchema.safeParse({
            ...base,
            emitted: true,
            queued: {
                attributes: {count: '500'},
                stampSeconds: 0.1,
                level: 'LEVEL_3',
            },
            task: {
                attributes: {count: '3500'},
                stampSeconds: 0.105,
                compiler: 'C2',
                level: 'LEVEL_4',
                compilationKind: 'OSR',
            },
            taskDone: {
                attributes: {success: '1', nmsize: '256'},
                stampSeconds: 0.112,
            },
            nmethod: {
                attributes: {address: '0x1000', entry: '0x1040'},
                stampSeconds: 0.11,
                compiler: 'C2',
                level: 'LEVEL_4',
                compilationKind: 'OSR',
            },
        });

        expect(result.success).toBe(true);
    });
});

describe('CompilationTimelineEventArraySchema', () => {
    const baseEvent = {
        type: 'QUEUE',
        timestampSeconds: 0.125,
        compileId: '7',
        compiler: 'C2',
        compilationKind: 'OSR',
        level: 'LEVEL_4',
    };

    it('rejects missing structured method parts, matching the contract', () => {
        // The backend always writes all four fields (null when unrecorded);
        // an absent field is a contract violation, not an old payload.
        const result = CompilationTimelineEventArraySchema.safeParse([{
            ...baseEvent,
            method: {methodId: 'method-1', name: 'run'},
        }]);

        expect(result.success).toBe(false);
    });

    it('still rejects wrong-typed structured method parts', () => {
        const result = CompilationTimelineEventArraySchema.safeParse([{
            ...baseEvent,
            method: {methodId: 'method-1', methodName: 42},
        }]);

        expect(result.success).toBe(false);
    });
});
