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
                queuedMillis: null,
                compileStartMillis: null,
                methodEmitMillis: null,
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
                stampMillis: 100,
                level: 'LEVEL_3',
            },
            task: {
                attributes: {count: '3500'},
                stampMillis: 105,
                compiler: 'C2',
                level: 'LEVEL_4',
                compilationKind: 'OSR',
            },
            taskDone: {
                attributes: {success: '1', nmsize: '256'},
                stampMillis: 112,
            },
            nmethod: {
                attributes: {address: '0x1000', entry: '0x1040'},
                stampMillis: 110,
                compiler: 'C2',
                level: 'LEVEL_4',
                compilationKind: 'OSR',
            },
        });

        expect(result.success).toBe(true);
    });
    it('preserves hierarchical additional tags and defaults legacy missing tags to empty arrays', () => {
        const queuedTag = {
            tagName: 'queued_detail',
            attributes: {owner: 'queued'},
            children: [{tagName: 'queued_leaf', attributes: {owner: 'leaf'}, children: []}],
        };
        const taskTag = {tagName: 'task_detail', attributes: {owner: 'task'}, children: []};
        const doneTag = {tagName: 'done_detail', attributes: {owner: 'done'}, children: []};
        const nmethodTag = {tagName: 'nmethod_detail', attributes: {owner: 'nmethod'}, children: []};
        const result = CompilationTimelineEntrySchema.parse({
            ...base,
            emitted: true,
            queued: {stampMillis: 100, level: null, additionalTags: [queuedTag]},
            task: {
                stampMillis: 105,
                compiler: null,
                level: null,
                compilationKind: null,
                additionalTags: [taskTag],
            },
            taskDone: {stampMillis: 110, additionalTags: [doneTag]},
            nmethod: {
                stampMillis: 120,
                compiler: null,
                level: null,
                compilationKind: null,
                additionalTags: [nmethodTag],
            },
        });

        expect(result).toMatchObject({
            queued: {additionalTags: [queuedTag]},
            task: {additionalTags: [taskTag]},
            taskDone: {additionalTags: [doneTag]},
            nmethod: {additionalTags: [nmethodTag]},
        });

        const legacy = CompilationTimelineEntrySchema.parse({
            ...base,
            queued: {stampMillis: 100, level: null},
            task: {stampMillis: 105, compiler: null, level: null, compilationKind: null},
            taskDone: {stampMillis: 110},
            nmethod: {stampMillis: 120, compiler: null, level: null, compilationKind: null},
        });
        expect(legacy).toMatchObject({
            queued: {additionalTags: []},
            task: {additionalTags: []},
            taskDone: {additionalTags: []},
            nmethod: {additionalTags: []},
        });
    });

    it('defaults missing children on legacy tag objects to empty arrays', () => {
        const result = CompilationTimelineEntrySchema.parse({
            ...base,
            queued: {
                stampMillis: 100,
                level: null,
                additionalTags: [{tagName: 'legacy_tag', attributes: {}}],
            },
        });

        expect(result.queued?.additionalTags).toMatchObject([{children: []}]);
    });
});

describe('CompilationTimelineEventArraySchema', () => {
    const baseEvent = {
        type: 'QUEUE',
        timestampMillis: 125,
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
