import {useCallback, useState} from 'react';
import type {WorkspaceSummary} from "@/lib/api/types.ts";

export type UseWorkspaceDialogStateResult = {
    open: boolean;
    workspace: WorkspaceSummary | null;
    openCreate: () => void;
    openEdit: (workspace: WorkspaceSummary) => void;
    handleOpenChange: (next: boolean) => void;
    clearWorkspace: (id: string) => void;
};

type WorkspaceDialogState =
    | { open: false; workspace: null }
    | { open: true; workspace: WorkspaceSummary | null };

const CLOSED_DIALOG: WorkspaceDialogState = {open: false, workspace: null};

export function useWorkspaceDialogState(): UseWorkspaceDialogStateResult {
    const [dialog, setDialog] = useState<WorkspaceDialogState>(CLOSED_DIALOG);

    const openCreate = useCallback(() => {
        setDialog({open: true, workspace: null});
    }, []);

    const openEdit = useCallback((workspace: WorkspaceSummary) => {
        setDialog({open: true, workspace});
    }, []);

    const handleOpenChange = useCallback((open: boolean) => {
        setDialog((current) => open
            ? {open: true, workspace: current.workspace}
            : CLOSED_DIALOG,
        );
    }, []);

    const clearWorkspace = useCallback((id: string) => {
        setDialog((current) =>
            current.workspace?.id === id ? CLOSED_DIALOG : current,
        );
    }, []);

    return {...dialog, openCreate, openEdit, handleOpenChange, clearWorkspace};
}
