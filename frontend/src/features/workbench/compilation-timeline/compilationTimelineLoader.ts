import type {LoaderFunctionArgs} from 'react-router';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {ApiError} from '@/lib/api/client.ts';
import {getCompilationTimeline} from '@/lib/api/compilation-timeline.ts';

export const COMPILATION_TIMELINE_ROUTE_ID = 'compilation-timeline';

export type CompilationTimelineLoaderData =
    | { kind: 'report'; events: CompilationTimelineEvent[] }
    | { kind: 'unavailable' };

export async function compilationTimelineLoader({
                                                    params,
                                                    request
                                                }: LoaderFunctionArgs): Promise<CompilationTimelineLoaderData> {
    const {workspaceId, sessionId} = params;
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }

    try {
        const events = await getCompilationTimeline(workspaceId, sessionId, request.signal);
        return {kind: 'report', events};
    } catch (error) {
        if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
            return {kind: 'unavailable'};
        }
        throw error;
    }
}
