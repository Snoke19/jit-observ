import {useCallback, useState} from 'react';
import DeleteWorkspaceDialog from './dialog/DeleteWorkspaceDialog.tsx';
import WorkspaceDialog from './dialog/WorkspaceDialog.tsx';
import {WorkspaceDataTable} from './WorkspaceDataTable.tsx';
import {useWorkspaceActions} from './hooks/useWorkspaceActions.ts';
import {ItemDialogHost} from '@/components/common/dialog/ItemDialogHost.tsx';
import {createItemDialogStore} from '@/hooks/createItemDialogStore.ts';
import type {WorkspaceSummary} from '@/lib/api/types.ts';

type WorkspaceListProps = {
    workspaces: WorkspaceSummary[];
    refreshing?: boolean;
};

export default function WorkspaceTable({workspaces, refreshing = false}: WorkspaceListProps) {
    const [formStore] = useState(() => createItemDialogStore<WorkspaceSummary>());
    const [deleteStore] = useState(() => createItemDialogStore<WorkspaceSummary>());

    const {saveWorkspace, deleteWorkspace} = useWorkspaceActions();
    const openCreateDialog = useCallback(() => formStore.open(), [formStore]);

    return (
        <>
            <WorkspaceDataTable
                workspaces={workspaces}
                refreshing={refreshing}
                onCreate={openCreateDialog}
                onEdit={formStore.open}
                onDelete={deleteStore.open}
            />

            <ItemDialogHost store={formStore} remount>
                {({open, item, setOpen}) => (
                    <WorkspaceDialog
                        open={open}
                        workspace={item}
                        onOpenChange={setOpen}
                        onSubmit={saveWorkspace}
                    />
                )}
            </ItemDialogHost>
            <ItemDialogHost store={deleteStore}>
                {({open, item, setOpen}) => (
                    <DeleteWorkspaceDialog
                        open={open}
                        workspace={item}
                        onOpenChange={setOpen}
                        onConfirm={deleteWorkspace}
                    />
                )}
            </ItemDialogHost>
        </>
    );
}
