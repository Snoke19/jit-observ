import {useCallback, useRef} from 'react';
import {useRevalidator} from 'react-router';
import {deleteWorkspace} from '@/lib/api/workspaces.ts';
import {toast} from '@/components/ui/toast.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';
import type {WorkspaceSummary} from "@/lib/api/types.ts";

type UseDeleteWorkspaceParams = {
    onDeleteSuccess: (id: string) => void;
    clearDialogWorkspace: (id: string) => void;
};

export function useDeleteWorkspace({onDeleteSuccess, clearDialogWorkspace}: UseDeleteWorkspaceParams) {
    const deletingIdsRef = useRef<Set<string>>(new Set());
    const revalidate = useRevalidator();

    const performDelete = useCallback(
        async (workspace: WorkspaceSummary): Promise<DeleteResult> => {
            if (deletingIdsRef.current.has(workspace.id)) {
                return 'already-in-progress';
            }
            deletingIdsRef.current.add(workspace.id);

            try {
                await deleteWorkspace(workspace.id);
            } finally {
                deletingIdsRef.current.delete(workspace.id);
            }

            void revalidate.revalidate();
            clearDialogWorkspace(workspace.id);
            onDeleteSuccess(workspace.id);
            toast.add({
                type: 'success',
                title: 'Workspace deleted',
                description: `${workspace.name} was deleted successfully.`,
            });

            return 'deleted';
        },
        [clearDialogWorkspace, onDeleteSuccess, revalidate],
    );

    return {handleDeleteConfirm: performDelete};
}
