import {useState} from 'react';
import {useRevalidator} from 'react-router';
import {toast} from '@/components/ui/toast.tsx';
import type {CreateSessionValues} from '../dialog/CreateSessionDialog.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';
import {createAndUploadSession, deleteSession} from "@/lib/api/sessions.ts";
import {formatApiRequestError} from "@/lib/api/errors.ts";
import type {SessionSummary} from "@/lib/api/types.ts";

type UseSessionActionsProps = {
    workspaceId: string;
};

export function useSessionActions({workspaceId}: UseSessionActionsProps) {
    const [isSubmitting, setIsSubmitting] = useState(false);
    const revalidate = useRevalidator();

    const handleCreateSubmit = async (values: CreateSessionValues) => {
        setIsSubmitting(true);
        const name = values.name || values.file?.name || '';

        try {
            try {
                const created = await createAndUploadSession(workspaceId, name, values.file, values.config);
                void revalidate.revalidate();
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

                void revalidate.revalidate();
            }
        } finally {
            setIsSubmitting(false);
        }
    };

    const handleDeleteConfirm = async (session: SessionSummary): Promise<DeleteResult> => {
        setIsSubmitting(true);
        try {
            await deleteSession(workspaceId, session.id);
            void revalidate.revalidate();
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
