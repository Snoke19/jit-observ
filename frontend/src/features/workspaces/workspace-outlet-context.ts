import {useOutletContext} from 'react-router';
import type {WorkspaceSummary} from '@/lib/api';

export type WorkspaceOutletContext = {
    workspace: WorkspaceSummary;
};

export function useWorkspaceOutletContext(): WorkspaceOutletContext {
    return useOutletContext<WorkspaceOutletContext>();
}
