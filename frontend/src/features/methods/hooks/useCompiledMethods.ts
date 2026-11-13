import {useCallback, useEffect, useState} from 'react';
import {ApiError, type CompiledMethodsReport, formatApiRequestError, getCompiledMethods} from '@/lib/api';

export type CompiledMethodsState =
    | { status: 'loading' }
    | { status: 'error'; message: string; notFound: boolean }
    | { status: 'unavailable'; message: string }
    | { status: 'success'; report: CompiledMethodsReport };

/**
 * Loads the compiled-methods analysis of one session. Error codes follow the
 * endpoint contract: SESSION_NOT_FOUND means the URL is stale (no retry),
 * REPORT_READ_FAILED means there is nothing to analyse yet or the persisted
 * report cannot be read (shown as an unavailable notice, retry allowed in
 * case the session finishes parsing in the meantime).
 */
export function useCompiledMethods(workspaceId: string, sessionId: string) {
    const [state, setState] = useState<CompiledMethodsState>({status: 'loading'});
    const [reloadToken, setReloadToken] = useState(0);

    const reload = useCallback(() => {
        setState({status: 'loading'});
        setReloadToken((token) => token + 1);
    }, []);

    useEffect(() => {
        const controller = new AbortController();

        getCompiledMethods(workspaceId, sessionId, controller.signal)
            .then((report) => {
                if (!controller.signal.aborted) {
                    setState({status: 'success', report});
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

                    if (error.code === 'REPORT_READ_FAILED') {
                        setState({
                            status: 'unavailable',
                            message: 'The compiled-methods analysis needs a completed session report.',
                        });
                        return;
                    }
                }

                setState({
                    status: 'error',
                    message: formatApiRequestError('Failed to load compiled methods', error),
                    notFound: false,
                });
            });

        return () => controller.abort();
    }, [workspaceId, sessionId, reloadToken]);

    return {state, reload};
}
