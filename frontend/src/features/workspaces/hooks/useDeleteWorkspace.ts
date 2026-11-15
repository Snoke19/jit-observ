import {useRevalidator} from 'react-router';
import {deleteWorkspace} from '@/lib/api/workspaces.ts';
import {toast} from '@/components/ui/toast.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';
import type {WorkspaceSummary} from '@/lib/api/types.ts';

export function useDeleteWorkspace() {
    const revalidate = useRevalidator();

    const handleDeleteConfirm = async (workspace: WorkspaceSummary): Promise<DeleteResult> => {
        await deleteWorkspace(workspace.id);

        void revalidate.revalidate();

        toast.add({
            type: 'success',
            title: 'Workspace deleted',
            description: `${workspace.name} was deleted successfully.`,
        });

        return 'deleted';
    };

    return {handleDeleteConfirm};
}
