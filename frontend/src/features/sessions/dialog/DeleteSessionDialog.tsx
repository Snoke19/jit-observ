import {ChartNoAxesCombined, FileText} from 'lucide-react';
import DeleteDialog, {type DeleteResult, type RemovedDataItem} from "@/components/common/dialog/DeleteDialog.tsx";
import type {SessionSummary} from "@/lib/api/types.ts";
import {formatApiRequestError} from "@/lib/api/errors.ts";

type DeleteSessionDialogProps = {
    open: boolean;
    session: SessionSummary | null;
    onOpenChange: (open: boolean) => void;
    onConfirm: (session: SessionSummary) => Promise<DeleteResult>;
};

const removedData: RemovedDataItem[] = [
    {
        icon: FileText,
        title: 'Uploaded Compilation Log',
        description: 'Raw HotSpot XML compilation stream and parser header lines',
    },
    {
        icon: ChartNoAxesCombined,
        title: 'Persisted ParserInfo & Reports',
        description: 'Parsed compilation tasks, inlining trees, and assembly artifacts',
    },
];

export default function DeleteSessionDialog({
                                                open,
                                                session,
                                                onOpenChange,
                                                onConfirm,
                                            }: DeleteSessionDialogProps) {
    const sessionName = session?.name ?? session?.id ?? '';

    return (
        <DeleteDialog
            open={open}
            item={session}
            entityLabel="session"
            itemName={sessionName}
            title="Delete Session"
            removedData={removedData}
            formatError={(error) => formatApiRequestError('Failed to delete session', error)}
            onOpenChange={onOpenChange}
            onConfirm={onConfirm}
            actionLabel="Delete Session"
            pendingLabel="Deleting Session…"
        />
    );
}
