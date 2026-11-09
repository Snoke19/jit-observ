import {useEffect, useState} from 'react';
import type {SessionSummary} from '@/lib/api';
import {listSessions} from '@/lib/api';
import {formatApiRequestError} from '@/lib/api/errors';

type SessionLoadState =
    | { workspaceId: string; status: 'loading' }
    | { workspaceId: string; status: 'success' }
    | { workspaceId: string; status: 'error'; message: string };

export type UseSessionLoaderResult = {
    loading: boolean;
    loadError: string | null;
    reload: () => void;
};

export function useSessionLoader(workspaceId: string, onSessionsChange: (sessions: SessionSummary[]) => void): UseSessionLoaderResult {
    const [loadState, setLoadState] = useState<SessionLoadState>({
        workspaceId,
        status: 'loading',
    });
    const [reloadToken, setReloadToken] = useState(0);

    const reload = () => {
        setLoadState({workspaceId, status: 'loading'});
        setReloadToken((token) => token + 1);
    };

    useEffect(() => {
        const controller = new AbortController();

        listSessions(workspaceId, controller.signal)
            .then((remoteSessions) => {
                if (!controller.signal.aborted) {
                    onSessionsChange(remoteSessions);
                    setLoadState({workspaceId, status: 'success'});
                }
            })
            .catch((error: unknown) => {
                if (!controller.signal.aborted) {
                    setLoadState({
                        workspaceId,
                        status: 'error',
                        message: formatApiRequestError(
                            'Failed to load sessions',
                            error,
                        ),
                    });
                }
            });

        return () => controller.abort();
        // onSessionsChange is a parent callback, not a reload trigger.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [workspaceId, reloadToken]);

    return {
        loading: loadState.workspaceId !== workspaceId || loadState.status === 'loading',
        loadError: loadState.workspaceId === workspaceId && loadState.status === 'error'
            ? loadState.message
            : null,
        reload,
    };
}
