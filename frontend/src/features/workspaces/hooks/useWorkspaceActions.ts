import {useRevalidator} from 'react-router';
import {createWorkspace, deleteWorkspace as deleteWorkspaceRequest, updateWorkspace} from '@/lib/api/workspaces.ts';
import type {WorkspaceFormValues} from '../dialog/WorkspaceDialog.tsx';
import {toast} from '@/components/ui/toast.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';
import type {WorkspaceRequest, WorkspaceSummary} from '@/lib/api/types.ts';

function toWorkspaceRequest(values: WorkspaceFormValues): WorkspaceRequest {
    const trimmedDescription = values.description.trim();
    return {
        name: values.name,
        description: trimmedDescription || null,
    };
}

export function useWorkspaceActions() {
    const revalidate = useRevalidator();

    const saveWorkspace = async (id: string | null, values: WorkspaceFormValues) => {
        if (id === null) {
            const created = await createWorkspace(toWorkspaceRequest(values));

            void revalidate.revalidate();

            toast.add({
                type: 'success',
                title: 'Workspace created',
                description: `${created.name} was created successfully.`,
            });
        } else {
            const updated = await updateWorkspace(id, toWorkspaceRequest(values));

            void revalidate.revalidate();

            toast.add({
                type: 'success',
                title: 'Workspace updated',
                description: `${updated.name} was updated successfully.`,
            });
        }
    };

    const deleteWorkspace = async (workspace: WorkspaceSummary): Promise<DeleteResult> => {
        await deleteWorkspaceRequest(workspace.id);

        void revalidate.revalidate();

        toast.add({
            type: 'success',
            title: 'Workspace deleted',
            description: `${workspace.name} was deleted successfully.`,
        });

        return 'deleted';
    };

    return {saveWorkspace, deleteWorkspace};
}
