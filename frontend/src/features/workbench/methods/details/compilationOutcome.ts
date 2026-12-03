import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

export function outcome(entry: CompilationTimelineEntry): 'Installed' | 'Failed' | 'Stale' | 'Unknown' {
    // Staleness is a specific lifecycle state and can coexist with failure.
    if (entry.stale) return 'Stale';
    if (entry.failed) return 'Failed';
    if (entry.emitted) return 'Installed';
    return 'Unknown';
}
