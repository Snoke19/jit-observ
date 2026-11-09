import {useState} from 'react';
import type {Session, SessionSummary} from '@/lib/api';
import {createAndUploadSession, deleteSession, formatApiRequestError} from '@/lib/api';
import {toast} from '@/components/ui/toast.tsx';
import type {CreateSessionValues} from '../dialog/CreateSessionDialog.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';
import type {SessionUpdater} from '../SessionTable.tsx';

type UseSessionActionsProps = {
    workspaceId: string;
    onSessionsChange: (updater: SessionUpdater) => void;
    reload: () => void;
};

function toSessionSummary(session: Session): SessionSummary {
    return {
        id: session.id,
        name: session.name,
        state: session.state,
        status: session.status,
    };
}

export function useSessionActions({workspaceId, onSessionsChange, reload}: UseSessionActionsProps) {
    const [isSubmitting, setIsSubmitting] = useState(false);

    /**
     * Create a new session and upload its compilation log in one request;
     * parsing completes synchronously and the response is the finished
     * session. Existing sessions cannot be re-uploaded; each compilation log
     * is its own session snapshot.
     */
    const handleCreateSubmit = async (values: CreateSessionValues) => {
        setIsSubmitting(true);
        const name = values.name || values.file?.name || '';

        try {
            try {
                const created = await createAndUploadSession(workspaceId, name, values.file, values.config);
                onSessionsChange((previous) => [toSessionSummary(created), ...previous]);
                toast.add({
                    type: 'success',
                    title: 'Session uploaded',
                    description: `${created.name ?? created.id} was uploaded and parsed successfully.`
                });
            } catch (error) {
                toast.add({
                    type: 'error',
                    title: 'Failed to create session',
                    description: formatApiRequestError('Failed', error)
                });
                // A rejected upload may still have created a FAILED session
                // row server-side (e.g. 422 INVALID_LOG); reload so the list
                // is reconciled with the server.
                reload();
            }
        } finally {
            setIsSubmitting(false);
        }
    };

    const handleDeleteConfirm = async (session: SessionSummary): Promise<DeleteResult> => {
        setIsSubmitting(true);
        try {
            await deleteSession(workspaceId, session.id);
            onSessionsChange((previous) => previous.filter((current) => current.id !== session.id));
            toast.add({
                type: 'success',
                title: 'Session deleted',
                description: `${session.name ?? session.id} was deleted.`
            });
            return 'deleted';
        } finally {
            setIsSubmitting(false);
        }
    };

    return {handleCreateSubmit, handleDeleteConfirm, isSubmitting};
}
