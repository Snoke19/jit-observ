import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

export function queued(stampSeconds: number | null): NonNullable<CompilationTimelineEntry['queued']> {
    return {
        stampSeconds,
        level: null,
    };
}

export function task(stampSeconds: number | null): NonNullable<CompilationTimelineEntry['task']> {
    return {
        stampSeconds,
        compiler: null,
        level: null,
        compilationKind: null,
    };
}

export function nmethod(stampSeconds: number | null): NonNullable<CompilationTimelineEntry['nmethod']> {
    return {
        stampSeconds,
        compiler: null,
        level: null,
        compilationKind: null,
    };
}

export function timelineEntry(overrides: Partial<CompilationTimelineEntry> = {}): CompilationTimelineEntry {
    return {
        compileId: '1',
        failureReason: null,
        taskFailed: false,
        stale: false,
        emitted: true,
        queued: null,
        task: null,
        taskDone: null,
        nmethod: null,
        ...overrides,
    };
}
