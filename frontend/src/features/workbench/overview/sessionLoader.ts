import type {ParserInfo, SessionState, SessionStatus} from "@/lib/api/types.ts";
import {getParserInfo} from "@/lib/api/sessions.ts";
import {createRouteLoader} from '@/features/workbench/loaderUtils.ts';

export const SESSION_ROUTE_ID = 'session';

export type SessionHeader = {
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

export const sessionLoader = createRouteLoader({
    requiredParams: ['workspaceId', 'sessionId'],
    missingParamsMessage: 'Missing workspace or session id.',
    reportUnavailableResult: {session: null, parser: {status: 'unavailable'}},
    fetchRouteData: async ({workspaceId, sessionId, request}): Promise<SessionLoaderData> => {
        const report = await getParserInfo(workspaceId, sessionId, request.signal);
        return {
            session: {
                name: report.sessionName,
                state: report.state,
                status: report.status,
            },
            parser: {status: 'success', info: report.parserInfo},
        };
    },
});
