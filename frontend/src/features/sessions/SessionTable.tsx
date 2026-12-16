import {useCallback, useState} from 'react';
import {useSessionActions} from '@/features/sessions/hooks/useSessionActions.ts';
import CreateSessionDialog from './dialog/CreateSessionDialog.tsx';
import DeleteSessionDialog from './dialog/DeleteSessionDialog.tsx';
import {SessionDataTable} from './SessionDataTable.tsx';
import {ItemDialogHost} from '@/components/common/dialog/ItemDialogHost.tsx';
import {createItemDialogStore} from '@/hooks/createItemDialogStore.ts';
import type {SessionSummary} from '@/lib/api/types.ts';

type SessionTableProps = {
    workspaceId: string;
    sessions: SessionSummary[];
    refreshing?: boolean;
};

export default function SessionTable({workspaceId, sessions, refreshing = false}: SessionTableProps) {
    const [formStore] = useState(() => createItemDialogStore<SessionSummary>());
    const [deleteStore] = useState(() => createItemDialogStore<SessionSummary>());

    const {createSession, deleteSession} = useSessionActions({workspaceId});
    const openCreateDialog = useCallback(() => formStore.open(), [formStore]);

    return (
        <>
            <SessionDataTable
                workspaceId={workspaceId}
                sessions={sessions}
                refreshing={refreshing}
                onCreate={openCreateDialog}
                onDelete={deleteStore.open}
            />

            <ItemDialogHost store={formStore} remount>
                {({open, setOpen}) => (
                    <CreateSessionDialog open={open} onOpenChange={setOpen} onSubmit={createSession}/>
                )}
            </ItemDialogHost>
            <ItemDialogHost store={deleteStore}>
                {({open, item, setOpen}) => (
                    <DeleteSessionDialog open={open} session={item} onOpenChange={setOpen} onConfirm={deleteSession}/>
                )}
            </ItemDialogHost>
        </>
    );
}
