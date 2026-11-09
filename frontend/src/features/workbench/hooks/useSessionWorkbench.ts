import {useCallback, useEffect, useState} from 'react';
import {
    ApiError,
    formatApiRequestError,
    getParserInfo,
    type ParserInfo,
    type SessionState,
    type SessionStatus,
} from '@/lib/api';

export type SessionLoadedInfo = {
    workspaceId: string;
    id: string;
    name: string | null;
};

export type SessionHeader = {
    id: string;
    name: string | null;
    state: SessionState;
    status: SessionStatus | null;
};

/**
 * Report panel state. A failed parser-info request surfaces as the
 * page-level error state, so the panel itself only ever shows a loaded
 * report or the "unavailable" notice.
 */
export type ParserState =
    | { status: 'unavailable' }
    | { status: 'success'; info: ParserInfo };

export type SessionWorkbenchState =
    | { status: 'loading' }
    | { status: 'error'; message: string; notFound: boolean }
    | { status: 'success'; session: SessionHeader | null; parser: ParserState };

export function useSessionWorkbench(
    workspaceId: string,
    sessionId: string,
    onSessionLoaded: (session: SessionLoadedInfo) => void,
) {
    const [state, setState] = useState<SessionWorkbenchState>({status: 'loading'});
    const [reloadToken, setReloadToken] = useState(0);

    const reload = useCallback(() => {
        setState({status: 'loading'});
        setReloadToken((token) => token + 1);
    }, []);

    useEffect(() => {
        const controller = new AbortController();

        getParserInfo(workspaceId, sessionId, controller.signal)
            .then((report) => {
                if (!controller.signal.aborted) {
                    setState({
                        status: 'success',
                        session: {
                            id: report.sessionId,
                            name: report.sessionName,
                            state: report.state,
                            status: report.status,
                        },
                        parser: {status: 'success', info: report.parserInfo},
                    });
                }
            })
            .catch((error) => {
                if (controller.signal.aborted) {
                    return;
                }

                if (error instanceof ApiError) {
                    if (error.code === 'SESSION_NOT_FOUND') {
                        setState({status: 'error', message: 'Session not found.', notFound: true});
                        return;
                    }

                    if (error.code === 'INVALID_REQUEST') {
                        setState({
                            status: 'error',
                            message: formatApiRequestError('Failed to load parser info', error),
                            notFound: true,
                        });
                        return;
                    }

                    if (error.code === 'REPORT_READ_FAILED') {
                        setState({status: 'success', session: null, parser: {status: 'unavailable'}});
                        return;
                    }
                }

                setState({
                    status: 'error',
                    message: formatApiRequestError('Failed to load parser info', error),
                    notFound: false,
                });
            });

        return () => controller.abort();
    }, [workspaceId, sessionId, reloadToken]);

    useEffect(() => {
        if (state.status === 'success') {
            onSessionLoaded({
                workspaceId,
                id: state.session?.id ?? sessionId,
                name: state.session?.name ?? null,
            });
        }
    }, [state, onSessionLoaded, workspaceId, sessionId]);

    return {state, reload};
}
