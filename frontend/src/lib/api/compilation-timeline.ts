import {apiFetch} from './client.ts';
import {type CompilationTimelineEvent, CompilationTimelineEventArraySchema,} from './types.ts';

export function getCompilationTimeline(workspaceId: string, sessionId: string, signal?: AbortSignal): Promise<CompilationTimelineEvent[]> {
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/compilation-timeline`,
        CompilationTimelineEventArraySchema,
        {signal},
    );
}
