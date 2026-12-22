import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {getCompilationTimeline} from '@/lib/api/compilation-timeline.ts';
import {createSessionLoader, loadReportOrUnavailable} from '@/features/workbench/loaderUtils.ts';

export const COMPILATION_TIMELINE_ROUTE_ID = 'compilation-timeline';

export type CompilationTimelineLoaderData =
    | { kind: 'report'; events: CompilationTimelineEvent[] }
    | { kind: 'unavailable' };

export const compilationTimelineLoader = createSessionLoader(
    async ({workspaceId, sessionId, request}): Promise<CompilationTimelineLoaderData> => {
        const result = await loadReportOrUnavailable(() =>
            getCompilationTimeline(workspaceId, sessionId, request.signal),
        );
        if (result.kind === 'unavailable') {
            return {kind: 'unavailable'};
        }
        return {kind: 'report', events: result.report};
    },
);
