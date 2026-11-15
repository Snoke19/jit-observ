import {useRef} from 'react';
import {useRevalidator} from 'react-router';
import {createWorkspace, updateWorkspace} from '@/lib/api/workspaces.ts';
import type {WorkspaceFormValues} from '../WorkspaceDialog.tsx';
import {toast} from '@/components/ui/toast.tsx';
import type {WorkspaceRequest} from "@/lib/api/types.ts";

function toWorkspaceRequest(values: WorkspaceFormValues): WorkspaceRequest {
    return {
        name: values.name,
        description: values.description.trim() ? values.description : null,
    };
}

export function useWorkspaceSubmissions() {
    const submittingRef = useRef(false);
    const revalidate = useRevalidator();

    const handleDialogSubmit = async (
        id: string | null,
        values: WorkspaceFormValues,
    ) => {
        if (submittingRef.current) {
            return;
        }

        submittingRef.current = true;

        try {
            if (id === null) {
                const created = await createWorkspace(toWorkspaceRequest(values));

                void revalidate.revalidate();

                toast.add({
                    type: 'success',
                    title: 'Workspace created',
                    description: `${created.name} was created successfully.`,
                });
            } else {
                const updated = await updateWorkspace(id, toWorkspaceRequest(values));

                void revalidate.revalidate();

                toast.add({
                    type: 'success',
                    title: 'Workspace updated',
                    description: `${updated.name} was updated successfully.`,
                });
            }
        } finally {
            submittingRef.current = false;
        }
    };

    return {handleDialogSubmit};
}
