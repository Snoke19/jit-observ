import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

export function queued(stampMillis: number | null): NonNullable<CompilationTimelineEntry['queued']> {
    return {
        stampMillis,
        level: null,
    };
}

export function task(stampMillis: number | null): NonNullable<CompilationTimelineEntry['task']> {
    return {
        stampMillis,
        compiler: null,
        level: null,
        compilationKind: null,
    };
}

export function nmethod(stampMillis: number | null): NonNullable<CompilationTimelineEntry['nmethod']> {
    return {
        stampMillis,
        compiler: null,
        level: null,
        compilationKind: null,
    };
}

export function taskDone(stampMillis: number | null): NonNullable<CompilationTimelineEntry['taskDone']> {
    return {
        stampMillis,
    };
}

export function timelineEntry(overrides: Partial<CompilationTimelineEntry> = {}): CompilationTimelineEntry {
    return {
        compileId: '1',
        failureReason: null,
        taskFailed: false,
        installed: true,
        queued: null,
        task: null,
        taskDone: null,
        nmethod: null,
        ...overrides,
    };
}
