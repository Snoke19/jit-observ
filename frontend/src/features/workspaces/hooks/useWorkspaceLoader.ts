import {useCallback, useEffect, useState} from 'react';
import {listWorkspaces} from '@/lib/api/workspaces';
import type {WorkspaceUpdater} from './useWorkspaceSubmissions.ts';
import {formatApiRequestError} from '@/lib/api/errors';

export type UseWorkspaceLoaderResult = {
    loading: boolean;
    loadError: string | null;
    reload: () => void;
};

export function useWorkspaceLoader(
    setWorkspaces: (updater: WorkspaceUpdater) => void,
    enabled: boolean,
): UseWorkspaceLoaderResult {
    const [loading, setLoading] = useState(true);
    const [loadError, setLoadError] = useState<string | null>(null);
    const [lastEnabled, setLastEnabled] = useState(enabled);
    if (enabled !== lastEnabled) {
        setLastEnabled(enabled);
        if (enabled) {
            setLoading(true);
            setLoadError(null);
        }
    }
    const [reloadToken, setReloadToken] = useState(0);

    const reload = useCallback(() => {
        setLoadError(null);
        setLoading(true);
        setReloadToken((token) => token + 1);
    }, []);

    useEffect(() => {
        if (!enabled) {
            return;
        }

        // WorkspaceProvider stays mounted across route changes; every entry to the
        // collection page starts a fresh request, with loading set during render.

        const controller = new AbortController();

        listWorkspaces(controller.signal)
            .then((summaries) => {
                if (!controller.signal.aborted) {
                    setWorkspaces(summaries);
                }
            })
            .catch((error: unknown) => {
                if (controller.signal.aborted) {
                    return;
                }
                setLoadError(formatApiRequestError(
                    'Failed to load workspaces',
                    error,
                ));
            })
            .finally(() => {
                if (!controller.signal.aborted) {
                    setLoading(false);
                }
            });

        return () => controller.abort();
        // App passes a stable state setter, so this only reruns on retry.
    }, [enabled, reloadToken, setWorkspaces]);

    return {loading: loading || (enabled && !lastEnabled), loadError, reload};
}
