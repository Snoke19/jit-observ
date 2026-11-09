import {useRef} from 'react';
import type {WorkspaceRequest, WorkspaceSummary} from '@/lib/api';
import {createWorkspace, updateWorkspace} from '@/lib/api/workspaces';
import type {WorkspaceFormValues} from '../WorkspaceDialog.tsx';
import {toast} from '@/components/ui/toast.tsx';

export type WorkspaceUpdater =
    | WorkspaceSummary[]
    | ((previous: WorkspaceSummary[]) => WorkspaceSummary[]);

type UseWorkspaceSubmissionsOptions = {
    setWorkspaces: (updater: WorkspaceUpdater) => void;
};

function toWorkspaceRequest(values: WorkspaceFormValues): WorkspaceRequest {
    return {
        name: values.name,
        description: values.description.trim() ? values.description : null,
    };
}

/**
 * Create/update operations for the workspace list. Failures are rethrown so the
 * open dialog can show the detailed error while keeping the user's input.
 */
export function useWorkspaceSubmissions({
                                            setWorkspaces,
                                        }: UseWorkspaceSubmissionsOptions) {
    const submittingRef = useRef(false);

    const handleDialogSubmit = async (
        id: string | null,
        values: WorkspaceFormValues,
    ) => {
        // State alone cannot close the same-tick double-submit window.
        if (submittingRef.current) {
            return;
        }

        submittingRef.current = true;

        try {
            if (id === null) {
                const created = await createWorkspace(toWorkspaceRequest(values));

                setWorkspaces((previous) => [created, ...previous]);

                toast.add({
                    type: 'success',
                    title: 'Workspace created',
                    description: `${created.name} was created successfully.`,
                });
            } else {
                const updated = await updateWorkspace(id, toWorkspaceRequest(values));

                setWorkspaces((previous) =>
                    previous.map((workspace) =>
                        workspace.id === id ? updated : workspace,
                    ),
                );

                toast.add({
                    type: 'success',
                    title: 'Workspace updated',
                    description: `${updated.name} was updated successfully.`,
                });
            }
        } finally {
            submittingRef.current = false;
        }
    };

    return {handleDialogSubmit};
}
