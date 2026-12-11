import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

export function outcome(entry: CompilationTimelineEntry): 'Installed' | 'Failed' | 'Stale' | 'Unknown' {

    if (entry.stale) return 'Stale';
    if (entry.taskFailed) return 'Failed';
    if (entry.emitted) return 'Installed';

    return 'Unknown';
}
