import {describe, expect, it} from 'vitest';
import {
    CompilationTimelineEntrySchema,
    CompilationTimelineEventArraySchema,
    CompiledMethodsReportSchema,
    CompiledMethodsStatisticsSchema,
    ParserInfoSchema,
    SessionSchema,
} from '@/lib/api/types.ts';

describe('ParserInfoSchema', () => {
    it('carries additional JVM version information', () => {
        const result = ParserInfoSchema.parse({
            logFile: 'hotspot.log',
            mainClass: 'com.example.Main',
            vmVersion: '17.0.20.1+10-LTS',
            vmVersionInfo: 'Eclipse Adoptium',
            parserName: 'JITWatch',
            parserVersion: '1.7.0',
            logFormat: 'HotSpot LogCompilation',
            baseTimestamp: 1_700_000_000_000,
            parseCompleted: true,
            headerLines: 3,
            classLoaderLines: 2,
            compilationLines: 10,
            assemblyLines: 40,
            totalClassifiedLines: 55,
            loggedClassLocationsCount: 1,
            warnings: [],
            modelClassesCount: 1,
            parseErrors: [],
            parserMessages: [],
        });

        expect(result.vmVersionInfo).toBe('Eclipse Adoptium');
    });
});

describe('SessionSchema', () => {
    const session = {
        id: 'session-1',
        workspaceId: 'workspace-1',
        createdAt: '2026-10-06T10:01:00Z',
        name: 'hotspot.log',
        state: 'DONE',
        status: 'OK',
        reportSize: 12345,
        done: true,
    };

    it('accepts the completed create-and-upload response', () => {
        expect(SessionSchema.parse(session)).toEqual(session);
    });
});

describe('CompiledMethodsReportSchema', () => {
    it('accepts the paginated methods payload without session aggregates', () => {
        const result = CompiledMethodsReportSchema.safeParse({
            methods: [],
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
        queued: null,
        task: null,
        taskDone: null,
        nmethod: null,
    };

    it('rejects legacy tag objects without the required children array', () => {
        const result = CompilationTimelineEntrySchema.safeParse({
            ...base,
            queued: {
                attributes: null,
                stampMillis: 100,
                level: null,
                additionalTags: [{tagName: 'legacy_tag', attributes: {}}],
            },
        });

        expect(result.success).toBe(false);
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
