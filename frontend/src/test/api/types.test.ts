import {describe, expect, it} from 'vitest';
import {CompilationTimelineEntrySchema, CompiledMethodsReportSchema} from '@/lib/api/types.ts';

describe('CompiledMethodsReportSchema', () => {
    it('accepts sparse enum-keyed compilation counts', () => {
        const result = CompiledMethodsReportSchema.safeParse({
            compiledMemberCount: 1,
            compilationCount: 1,
            emittedCount: 1,
            failedCount: 0,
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
        failed: false,
        stale: false,
        compiler: null,
        compilationKind: null,
        level: null,
        queuedSeconds: null,
        compileStartSeconds: null,
        methodEmitSeconds: null,
        iicount: null,
        nativeSize: null,
        osrBci: null,
        bytes: null,
        count: null,
        backEdgeCount: null,
        blocking: null,
    };

    it('requires explicit emission state independently of the emission timestamp', () => {
        expect(CompilationTimelineEntrySchema.safeParse({...base, emitted: true}).success).toBe(true);
        expect(CompilationTimelineEntrySchema.safeParse({...base, emitted: false}).success).toBe(true);
        expect(CompilationTimelineEntrySchema.safeParse(base).success).toBe(false);
    });
});
