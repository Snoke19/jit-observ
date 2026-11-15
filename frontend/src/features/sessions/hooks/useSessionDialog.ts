import {useState} from 'react';
import type {SessionSummary} from '@/lib/api/types.ts';

export function useSessionDialog() {
    const [isCreateOpen, setIsCreateOpen] = useState(false);
    const [deletingSession, setDeletingSession] = useState<SessionSummary | null>(null);

    const openCreate = () => {
        setIsCreateOpen(true);
    };

    const closeCreate = (open: boolean) => {
        setIsCreateOpen(open);
    };

    const openDelete = (session: SessionSummary) => setDeletingSession(session);
    const closeDelete = () => setDeletingSession(null);

    return {
        isCreateOpen,
        deletingSession,
        openCreate,
        closeCreate,
        openDelete,
        closeDelete,
    };
}