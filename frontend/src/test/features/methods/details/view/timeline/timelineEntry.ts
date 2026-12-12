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

export function taskDone(stampSeconds: number | null): NonNullable<CompilationTimelineEntry['taskDone']> {
    return {
        stampSeconds,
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
