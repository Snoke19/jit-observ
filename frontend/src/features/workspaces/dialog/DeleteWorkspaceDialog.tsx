import {ChartNoAxesCombined, History, Settings} from 'lucide-react';
import {formatApiRequestError} from '@/lib/api/errors.ts';
import DeleteDialog, {type DeleteResult, type RemovedDataItem} from "@/components/common/dialog/DeleteDialog.tsx";
import type {WorkspaceSummary} from "@/lib/api/types.ts";

type DeleteWorkspaceDialogProps = {
    open: boolean;
    workspace: WorkspaceSummary | null;
    onOpenChange: (open: boolean) => void;
    onConfirm: (workspace: WorkspaceSummary) => Promise<DeleteResult>;
};

const removedData: RemovedDataItem[] = [
    {
        icon: Settings,
        title: 'Workspace Details',
        description: 'Workspace name, description, and creation metadata',
    },
    {
        icon: History,
        title: 'All Diagnostic Sessions',
        description: 'Every session belonging to this workspace, including its current state',
    },
    {
        icon: ChartNoAxesCombined,
        title: 'Persisted Analysis Reports',
        description: 'Stored parser reports generated from uploaded HotSpot compilation logs',
    },
];

export default function DeleteWorkspaceDialog({
                                                  open,
                                                  workspace,
                                                  onOpenChange,
                                                  onConfirm,
                                              }: DeleteWorkspaceDialogProps) {
    const workspaceName = workspace?.name ?? '';

    return (
        <DeleteDialog
            open={open}
            item={workspace}
            entityLabel="workspace"
            itemName={workspaceName}
            title="Delete Workspace"
            removedData={removedData}
            formatError={(error) => formatApiRequestError('Failed to delete workspace', error)}
            onOpenChange={onOpenChange}
            onConfirm={onConfirm}
            actionLabel="Delete Workspace"
            pendingLabel="Deleting Workspace..."
        />
    );
}
