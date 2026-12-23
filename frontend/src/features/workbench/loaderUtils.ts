import type {LoaderFunctionArgs} from 'react-router';
import {ApiError} from '@/lib/api/client.ts';

type SessionLoaderContext = {
    workspaceId: string;
    sessionId: string;
    request: Request;
};

type SessionLoaderOptions<TData> = {
    /** When provided, a REPORT_READ_FAILED ApiError resolves to this value. */
    reportUnavailableResult?: TData;
};

/**
 * Builds a session-scoped route loader: validates the session params, injects
 * them and the router request into the handler, and optionally maps missing
 * reports to a loader-specific unavailable result.
 */
export function createSessionLoader<TData>(handler: (ctx: SessionLoaderContext) => Promise<TData>,
                                           options: SessionLoaderOptions<TData> = {}) {
    return async ({params, request}: LoaderFunctionArgs): Promise<TData> => {
        const {workspaceId, sessionId} = params;
        if (!workspaceId || !sessionId) {
            throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
        }

        try {
            return await handler({workspaceId, sessionId, request});
        } catch (error) {
            if (options.reportUnavailableResult !== undefined &&
                error instanceof ApiError &&
                error.code === 'REPORT_READ_FAILED') {
                return options.reportUnavailableResult;
            }
            throw error;
        }
    };
}
