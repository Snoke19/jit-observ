import {useRevalidator} from 'react-router';
import {toast} from '@/components/ui/toast.tsx';
import type {CreateSessionValues} from '../dialog/CreateSessionDialog.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';
import {createAndUploadSession, deleteSession} from '@/lib/api/sessions.ts';
import type {SessionSummary} from '@/lib/api/types.ts';

type UseSessionActionsProps = {
    workspaceId: string;
};

export function useSessionActions({workspaceId}: UseSessionActionsProps) {
    const revalidate = useRevalidator();

    const handleCreateSubmit = async (values: CreateSessionValues) => {
        const name = values.name || values.file?.name || '';
        let created;

        try {
            created = await createAndUploadSession(workspaceId, name, values.file, values.config);
        } catch (error) {
            void revalidate.revalidate();
            throw error;
        }

        void revalidate.revalidate();
        toast.add({
            type: 'success',
            title: 'Session uploaded',
            description: `${created.name ?? created.id} was uploaded and parsed successfully.`,
        });
    };

    const handleDeleteConfirm = async (session: SessionSummary): Promise<DeleteResult> => {
        await deleteSession(workspaceId, session.id);
        void revalidate.revalidate();
        toast.add({
            type: 'success',
            title: 'Session deleted',
            description: `${session.name ?? session.id} was deleted.`,
        });
        return 'deleted';
    };

    return {handleCreateSubmit, handleDeleteConfirm};
}
