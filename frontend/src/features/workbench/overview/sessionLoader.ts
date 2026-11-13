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

export type SessionLoaderData = {
    session: SessionHeader | null;
    parser: ParserState;
};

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

export function useSessionRouteData(): SessionLoaderData | undefined {
    return useRouteLoaderData(SESSION_ROUTE_ID) as SessionLoaderData | undefined;
}

type SessionErrorView = {
    message: string;
    retryable: boolean;
};

export function classifySessionError(error: unknown, action: string): SessionErrorView {
    if (error instanceof ApiError) {
        if (error.code === 'SESSION_NOT_FOUND') {
            return {message: 'Session not found.', retryable: false};
        }

        if (error.code === 'INVALID_REQUEST') {
            return {
                message: formatApiRequestError(`Failed to ${action}`, error),
                retryable: false,
            };
        }
    }

    return {message: formatApiRequestError(`Failed to ${action}`, error), retryable: true};
}
