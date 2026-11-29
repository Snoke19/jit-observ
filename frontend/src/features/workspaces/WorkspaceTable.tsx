import {useCallback, useState} from 'react';
import DeleteWorkspaceDialog from './dialog/DeleteWorkspaceDialog.tsx';
import WorkspaceDialog, {type WorkspaceFormValues} from './dialog/WorkspaceDialog.tsx';
import {WorkspaceDataTable} from './WorkspaceDataTable.tsx';
import {useWorkspaceActions} from './hooks/useWorkspaceActions.ts';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';
import {createItemDialogStore, type ItemDialogStore} from '@/hooks/createItemDialogStore.ts';
import type {WorkspaceSummary} from '@/lib/api/types.ts';

type WorkspaceListProps = {
    workspaces: WorkspaceSummary[];
    refreshing?: boolean;
};

type WorkspaceDialogSaveProps = {
    store: ItemDialogStore<WorkspaceSummary>;
    onSubmit: (id: string | null, values: WorkspaceFormValues) => void | Promise<void>;
};

type DeleteDialogHostProps = {
    store: ItemDialogStore<WorkspaceSummary>;
    onConfirm: (workspace: WorkspaceSummary) => Promise<DeleteResult>;
};

export default function WorkspaceTable({workspaces, refreshing = false}: WorkspaceListProps) {
    const [workspaceDialogStore] = useState(() => createItemDialogStore<WorkspaceSummary>());
    const [deleteDialogStore] = useState(() => createItemDialogStore<WorkspaceSummary>());

    const {saveWorkspace, deleteWorkspace} = useWorkspaceActions();
    const openCreateDialog = useCallback(() => workspaceDialogStore.open(), [workspaceDialogStore]);

    return (
        <>
            <WorkspaceDataTable
                workspaces={workspaces}
                refreshing={refreshing}
                onCreate={openCreateDialog}
                onEdit={workspaceDialogStore.open}
                onDelete={deleteDialogStore.open}
            />

            <WorkspaceDialogSave store={workspaceDialogStore} onSubmit={saveWorkspace}/>
            <DeleteDialogHost store={deleteDialogStore} onConfirm={deleteWorkspace}/>
        </>
    );
}

function WorkspaceDialogSave({store, onSubmit}: WorkspaceDialogSaveProps) {
    const {open, item} = store.useDialogState();

    return (
        <WorkspaceDialog
            key={`${open}:${item?.id ?? 'new'}`}
            open={open}
            workspace={item}
            onOpenChange={store.setOpen}
            onSubmit={onSubmit}
        />
    );
}

function DeleteDialogHost({store, onConfirm}: DeleteDialogHostProps) {
    const {open, item} = store.useDialogState();

    return (
        <DeleteWorkspaceDialog
            open={open}
            workspace={item}
            onOpenChange={store.setOpen}
            onConfirm={onConfirm}
        />
    );
}
