import type {LoaderFunctionArgs} from 'react-router';
import {ApiError} from "@/lib/api/client.ts";

export type SessionRouteParams = {
    workspaceId?: string;
    sessionId?: string;
};

export type ResolvedSessionParams = {
    workspaceId: string;
    sessionId: string;
};

/**
 * Validates that the route params carry both a workspace id and a session id.
 * Throws an `INVALID_REQUEST` ApiError when either is missing.
 */
export function requireSessionParams(params: SessionRouteParams): ResolvedSessionParams {
    const {workspaceId, sessionId} = params;
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }
    return {workspaceId, sessionId};
}

export type ReportResult<T> =
    | { kind: 'report'; report: T }
    | { kind: 'unavailable' };

/**
 * Runs a report-loading async function, converting a REPORT_READ_FAILED
 * ApiError into an unavailable result. All other errors are rethrown.
 */
export async function loadReportOrUnavailable<T>(load: () => Promise<T>): Promise<ReportResult<T>> {
    try {
        return {kind: 'report', report: await load()};
    } catch (error) {
        if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
            return {kind: 'unavailable'};
        }
        throw error;
    }
}

export type SessionLoaderContext = {
    workspaceId: string;
    sessionId: string;
    request: Request;
};

/**
 * Wraps a session-scoped loader body so it doesn't need to call
 * requireSessionParams itself — workspaceId/sessionId are resolved and
 * injected, alongside the original request, into the handler.
 */
export function createSessionLoader<TData>(handler: (ctx: SessionLoaderContext) => Promise<TData>) {
    return async ({params, request}: LoaderFunctionArgs): Promise<TData> => {
        const {workspaceId, sessionId} = requireSessionParams(params);
        return handler({workspaceId, sessionId, request});
    };
}
