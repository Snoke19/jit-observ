import {useCallback} from 'react';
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
    const {revalidate} = useRevalidator();

    const saveWorkspace = useCallback(async (id: string | null, values: WorkspaceFormValues) => {
        const request = toWorkspaceRequest(values);
        const isCreate = id === null;
        const saved = isCreate
            ? await createWorkspace(request)
            : await updateWorkspace(id, request);

        void revalidate();

        toast.add({
            type: 'success',
            title: isCreate ? 'Workspace created' : 'Workspace updated',
            description: `${saved.name} was ${isCreate ? 'created' : 'updated'} successfully.`,
        });
    }, [revalidate]);

    const deleteWorkspace = useCallback(async (workspace: WorkspaceSummary): Promise<DeleteResult> => {
        await deleteWorkspaceRequest(workspace.id);

        void revalidate();

        toast.add({
            type: 'success',
            title: 'Workspace deleted',
            description: `${workspace.name} was deleted successfully.`,
        });

        return 'deleted';
    }, [revalidate]);

    return {saveWorkspace, deleteWorkspace};
}
