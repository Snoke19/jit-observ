import {createContext, useContext} from 'react';
import type {SessionSummary, WorkspaceSummary} from '@/lib/api';
import type {SessionUpdater} from '@/features/sessions/SessionTable.tsx';
import type {WorkspaceUpdater} from './hooks/useWorkspaceSubmissions.ts';

export type WorkspacesContextValue = {
    /** Workspace summaries, with session counts refreshed from the cache. */
    workspaces: WorkspaceSummary[];
    onWorkspacesChange: (updater: WorkspaceUpdater) => void;
    loading: boolean;
    loadError: string | null;
    onRetryWorkspaces: () => void;
    sessionsForWorkspace: (workspaceId: string) => SessionSummary[];
    onSessionsChange: (workspaceId: string, updater: SessionUpdater) => void;
    onWorkspaceDeleted: (workspace: WorkspaceSummary) => void;
};

export const WorkspacesContext = createContext<WorkspacesContextValue | null>(null);

export function useWorkspaces(): WorkspacesContextValue {
    const value = useContext(WorkspacesContext);
    if (!value) {
        throw new Error('useWorkspaces must be used within WorkspacesProvider');
    }
    return value;
}
