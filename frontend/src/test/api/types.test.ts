import {describe, expect, it} from 'vitest';
import {CompilationTimelineEntrySchema, CompiledMethodsReportSchema} from '@/lib/api/types.ts';

describe('CompiledMethodsReportSchema', () => {
    it('accepts sparse enum-keyed compilation counts', () => {
        const result = CompiledMethodsReportSchema.safeParse({
            compiledMemberCount: 1,
            compilationCount: 1,
            emittedCount: 1,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {C2: 1},
            compilationKindsCount: {},
            levelsCount: {LEVEL_4: 1},
            nativeBytesKnown: 128,
            methods: [],
        });

        expect(result.success).toBe(true);
    });

    it('rejects unknown enum keys in compilation counts', () => {
        const result = CompiledMethodsReportSchema.safeParse({
            compiledMemberCount: 0,
            compilationCount: 0,
            emittedCount: 0,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {GRAAL: 1},
            compilationKindsCount: {},
            levelsCount: {},
            nativeBytesKnown: 0,
            methods: [],
        });

        expect(result.success).toBe(false);
    });

    it('accepts missing method type metadata', () => {
        const result = CompiledMethodsReportSchema.safeParse({
            compiledMemberCount: 0,
            compilationCount: 0,
            emittedCount: 0,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {},
            compilationKindsCount: {},
            levelsCount: {},
            nativeBytesKnown: 0,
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

    it('requires explicit emission state independently of the emission timestamp', () => {
        expect(CompilationTimelineEntrySchema.safeParse({...base, emitted: true}).success).toBe(true);
        expect(CompilationTimelineEntrySchema.safeParse({...base, emitted: false}).success).toBe(true);
        expect(CompilationTimelineEntrySchema.safeParse(base).success).toBe(false);
    });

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
