import {useCallback, useEffect, useRef} from 'react';
import type {WorkspaceSummary} from '@/lib/api';
import {deleteWorkspace} from '@/lib/api/workspaces';
import type {WorkspaceUpdater} from './useWorkspaceSubmissions.ts';
import {toast} from '@/components/ui/toast.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';

type UseDeleteWorkspaceParams = {
    setWorkspaces: (updater: WorkspaceUpdater) => void;
    onDeleted?: (workspace: WorkspaceSummary) => void | Promise<void>;
    onDeleteSuccess: (id: string) => void;
    clearDialogWorkspace: (id: string) => void;
};

export function useDeleteWorkspace({
                                       setWorkspaces,
                                       onDeleted,
                                       onDeleteSuccess,
                                       clearDialogWorkspace,
                                   }: UseDeleteWorkspaceParams) {
    const deletingIdsRef = useRef<Set<string>>(new Set());
    const onDeletedRef = useRef(onDeleted);

    useEffect(() => {
        onDeletedRef.current = onDeleted;
    }, [onDeleted]);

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

            setWorkspaces((previous) =>
                previous.filter((current) => current.id !== workspace.id),
            );
            clearDialogWorkspace(workspace.id);
            onDeleteSuccess(workspace.id);
            toast.add({
                type: 'success',
                title: 'Workspace deleted',
                description: `${workspace.name} was deleted successfully.`,
            });

            const showFollowUpError = () => {
                toast.add({
                    type: 'error',
                    title: 'Workspace deleted with a warning',
                    description: `Workspace "${workspace.name}" was deleted, but a follow-up action failed.`,
                });
            };

            try {
                const notification = onDeletedRef.current?.(workspace);
                void Promise.resolve(notification).catch(showFollowUpError);
            } catch {
                showFollowUpError();
            }

            return 'deleted';
        },
        [clearDialogWorkspace, onDeleteSuccess, setWorkspaces],
    );

    return {handleDeleteConfirm: performDelete};
}
