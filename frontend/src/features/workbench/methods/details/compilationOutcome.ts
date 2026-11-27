import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

export function outcome(entry: CompilationTimelineEntry): 'Installed' | 'Failed' | 'Unknown' {
    if (entry.failed) return 'Failed';
    if (entry.methodEmitSeconds !== null) return 'Installed';
    return 'Unknown';
}
