import type {LoaderFunctionArgs} from 'react-router';
import {useRouteLoaderData} from 'react-router';
import {
    ApiError,
    formatApiRequestError,
    getParserInfo,
    type ParserInfo,
    type SessionState,
    type SessionStatus,
} from '@/lib/api';

/** Route id of the session workbench route in the router configuration. */
export const SESSION_ROUTE_ID = 'session';

export type SessionHeader = {
    id: string;
    name: string | null;
    state: SessionState;
    status: SessionStatus | null;
};

export type ParserState =
    | { status: 'unavailable' }
    | { status: 'success'; info: ParserInfo };

/** What the session route loader provides to the workbench and the breadcrumb. */
export type SessionLoaderData = {
    /** Null when the session exists but has no readable report (not parsed yet). */
    session: SessionHeader | null;
    parser: ParserState;
};

/**
 * Loads the session's parser-info report for the workbench route. The report
 * rides with session metadata (id, name, state, status), so no session-list
 * request is made. A missing or unreadable report is a supported state — the
 * workbench renders the unavailable-report panel — while every other failure
 * (unknown session, network, storage) throws for the route error boundary.
 */
export async function sessionLoader({params, request}: LoaderFunctionArgs): Promise<SessionLoaderData> {
    const workspaceId = params.workspaceId;
    const sessionId = params.sessionId;
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }

    try {
        const report = await getParserInfo(workspaceId, sessionId, request.signal);
        return {
            session: {
                id: report.sessionId,
                name: report.sessionName,
                state: report.state,
                status: report.status,
            },
            parser: {status: 'success', info: report.parserInfo},
        };
    } catch (error) {
        if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
            return {session: null, parser: {status: 'unavailable'}};
        }
        throw error;
    }
}

/** Typed accessor for the session route's loader data (undefined on failure). */
export function useSessionRouteData(): SessionLoaderData | undefined {
    return useRouteLoaderData(SESSION_ROUTE_ID) as SessionLoaderData | undefined;
}

type SessionErrorView = {
    message: string;
    retryable: boolean;
};

/**
 * Classifies a session route failure. Expected cases are handled by their
 * API error code, never by message text; anything unexpected stays retryable.
 */
export function classifySessionError(error: unknown): SessionErrorView {
    if (error instanceof ApiError) {
        if (error.code === 'SESSION_NOT_FOUND') {
            return {message: 'Session not found.', retryable: false};
        }

        if (error.code === 'INVALID_REQUEST') {
            // A malformed session id cannot fix itself, so Retry is pointless.
            return {
                message: formatApiRequestError('Failed to load parser info', error),
                retryable: false,
            };
        }
    }

    return {message: formatApiRequestError('Failed to load parser info', error), retryable: true};
}
