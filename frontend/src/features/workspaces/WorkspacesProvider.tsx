import {useCallback, useMemo, useState} from 'react';
import {Outlet, useMatch} from 'react-router';
import type {SessionSummary, WorkspaceSummary} from '@/lib/api';
import type {SessionUpdater} from '@/features/sessions/SessionTable.tsx';
import {useWorkspaceLoader} from './hooks/useWorkspaceLoader.ts';
import {WorkspacesContext, type WorkspacesContextValue} from './workspaces-context.ts';

/**
 * Route-level provider for /workspaces… screens: loads the workspace
 * collection on its page and keeps a per-workspace session cache shared by
 * the sessions and workbench routes during client-side navigation. Session
 * routes also load the collection once on a fresh page load so the breadcrumb
 * can resolve the workspace name instead of falling back to the raw ID.
 */
export default function WorkspacesProvider() {
    const [workspaces, setWorkspaces] = useState<WorkspaceSummary[]>([]);
    const isWorkspacesPage = Boolean(useMatch({path: '/workspaces', end: true}));
    const needsCollection = !isWorkspacesPage && workspaces.length === 0;
    const {loading, loadError, reload} = useWorkspaceLoader(
        setWorkspaces,
        isWorkspacesPage || needsCollection,
    );
    const [sessionsByWorkspace, setSessionsByWorkspace] = useState<
        Record<string, SessionSummary[]>
    >({});

    const workspacesWithCounts = useMemo(
        () =>
            workspaces.map((workspace) => {
                const sessions = sessionsByWorkspace[workspace.id];
                return sessions
                    ? {...workspace, sessionCount: sessions.length}
                    : workspace;
            }),
        [workspaces, sessionsByWorkspace],
    );

    const handleSessionsChange = useCallback(
        (workspaceId: string, updater: SessionUpdater) => {
            setSessionsByWorkspace((previous) => {
                const current = previous[workspaceId] ?? [];
                return {
                    ...previous,
                    [workspaceId]: typeof updater === 'function' ? updater(current) : updater,
                };
            });
        },
        [],
    );

    const handleWorkspaceDeleted = useCallback((workspace: WorkspaceSummary) => {
        setSessionsByWorkspace((previous) => {
            if (!(workspace.id in previous)) {
                return previous;
            }
            const next = {...previous};
            delete next[workspace.id];
            return next;
        });
    }, []);

    const value: WorkspacesContextValue = {
        workspaces: workspacesWithCounts,
        onWorkspacesChange: setWorkspaces,
        loading,
        loadError,
        onRetryWorkspaces: reload,
        sessionsForWorkspace: (workspaceId) => sessionsByWorkspace[workspaceId] ?? [],
        onSessionsChange: handleSessionsChange,
        onWorkspaceDeleted: handleWorkspaceDeleted,
    };

    return (
        <WorkspacesContext.Provider value={value}>
            <Outlet/>
        </WorkspacesContext.Provider>
    );
}
