import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {getCompilationTimeline} from '@/lib/api/compilation-timeline.ts';
import {createSessionLoader} from '@/features/workbench/loaderUtils.ts';

export const COMPILATION_TIMELINE_ROUTE_ID = 'compilation-timeline';

export type CompilationTimelineLoaderData =
    | { kind: 'report'; events: CompilationTimelineEvent[] }
    | { kind: 'unavailable' };

export const compilationTimelineLoader = createSessionLoader(
    async ({workspaceId, sessionId, request}): Promise<CompilationTimelineLoaderData> => {
        const events = await getCompilationTimeline(workspaceId, sessionId, request.signal);
        return {kind: 'report', events};
    },
    {reportUnavailableResult: {kind: 'unavailable'}},
);
