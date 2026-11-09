import {useOutletContext} from 'react-router';
import type {WorkspaceSummary} from '@/lib/api';
import type {SessionLoadedInfo} from '@/features/workbench/hooks/useSessionWorkbench.ts';

/** What WorkspaceLayout passes to its nested routes via <Outlet context>. */
export type WorkspaceOutletContext = {
    workspace: WorkspaceSummary;
    onSessionLoaded: (session: SessionLoadedInfo) => void;
};

export function useWorkspaceOutletContext(): WorkspaceOutletContext {
    return useOutletContext<WorkspaceOutletContext>();
}
