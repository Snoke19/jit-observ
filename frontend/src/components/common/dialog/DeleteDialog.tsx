import {CircleAlert, type LucideIcon} from 'lucide-react';
import {FormDialog} from './FormDialog.tsx';
import {Card, CardContent} from '@/components/ui/card.tsx';
import {useDialogSubmit} from '@/hooks/useDialogSubmit.ts';

export type DeleteResult = 'deleted' | 'already-in-progress';

export type RemovedDataItem = {
    icon: LucideIcon;
    title: string;
    description: string;
};

type DeleteConfirmationDialogProps<T> = {
    open: boolean;
    item: T | null;
    entityLabel: string;
    itemName: string;
    title: string;
    removedData: RemovedDataItem[];
    formatError: (error: unknown) => string;
    onOpenChange: (open: boolean) => void;
    onConfirm: (item: T) => Promise<DeleteResult>;
    actionLabel: string;
    pendingLabel: string;
};

export default function DeleteDialog<T>({
                                            open,
                                            item,
                                            entityLabel,
                                            itemName,
                                            title,
                                            removedData,
                                            formatError,
                                            onOpenChange,
                                            onConfirm,
                                            actionLabel,
                                            pendingLabel,
                                        }: DeleteConfirmationDialogProps<T>) {

    const {submitting, submitError, setSubmitError, handleOpenChange, submit} = useDialogSubmit({
        open,
        onOpenChange,
        formatError,
    });

    const handleConfirm = () => {
        if (!item) return;

        void submit(async () => {
            if ((await onConfirm(item)) !== 'deleted') {
                setSubmitError('A delete for this item is already in progress.');
                return 'keep-open';
            }
        });
    };

    return (
        <FormDialog
            open={open}
            onOpenChange={handleOpenChange}
            title={title}
            description={
                <div
                    className="flex items-start gap-2.5 rounded-lg border border-destructive/30 bg-destructive/10 p-3 text-xs text-destructive">
                    <CircleAlert aria-hidden="true" size={16} className="mt-0.5 shrink-0"/>
                    <div>
                        <span className="font-medium">Are you sure you want to delete {entityLabel}{' '}</span>
                        <span className="font-mono font-semibold">&apos;{itemName}&apos;</span>
                        <span>? This action cannot be undone.</span>
                    </div>
                </div>
            }
            submitDisabled={!item}
            onSubmit={handleConfirm}
            submitting={submitting}
            error={submitError}
            submitLabel={actionLabel}
            pendingLabel={pendingLabel}
            submitVariant="destructive"
        >
            <div className="flex flex-col gap-2">
                <p className="font-mono text-xs font-semibold tracking-wider text-muted-foreground uppercase">
                    The following data will be permanently removed:
                </p>
                <Card size="sm" className="bg-muted text-xs">
                    <CardContent>
                        <div className="flex flex-col gap-2">
                            {removedData.map(({icon: Icon, title: itemTitle, description: itemDescription}) => (
                                <div key={itemTitle} className="flex items-start gap-2.5">
                                    <Icon aria-hidden="true" size={16} className="mt-0.5 shrink-0 text-destructive"/>
                                    <div>
                                        <div className="font-medium">{itemTitle}</div>
                                        <div className="text-xs text-muted-foreground">{itemDescription}</div>
                                    </div>
                                </div>
                            ))}
                        </div>
                    </CardContent>
                </Card>
            </div>
        </FormDialog>
    );
}
