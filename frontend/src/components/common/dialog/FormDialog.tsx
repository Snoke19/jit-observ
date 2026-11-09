import {type ComponentProps, type ReactNode} from 'react';
import SpinnerIcon from '@/components/common/icons/SpinnerIcon.tsx';
import {Button} from '@/components/ui/button.tsx';
import {
    Dialog,
    DialogClose,
    DialogContent,
    DialogDescription,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from '@/components/ui/dialog.tsx';

type FormDialogProps = {
    open: boolean;
    onOpenChange: (open: boolean) => void;
    title: ReactNode;
    description?: ReactNode;
    submitDisabled?: boolean;

    onSubmit: () => void | Promise<void>;
    submitting: boolean;
    error?: string | null;
    submitLabel: string;
    pendingLabel: string;
    submitVariant?: 'default' | 'destructive';
    cancelLabel?: string;

    dialogId?: string;
    children: ReactNode;
};

export function FormDialog({
                               open,
                               onOpenChange,
                               title,
                               description,
                               submitDisabled,
                               onSubmit,
                               submitting,
                               error,
                               submitLabel,
                               pendingLabel,
                               submitVariant = 'default',
                               cancelLabel = 'Cancel',
                               dialogId,
                               children,
                           }: FormDialogProps) {

    const handleSubmit: ComponentProps<'form'>['onSubmit'] = (event) => {
        event.preventDefault();
        void onSubmit();
    };

    return (
        <Dialog open={open} onOpenChange={onOpenChange}>
            <DialogContent
                id={dialogId}
                showCloseButton={true}
                className={'max-h-[calc(100dvh-2rem)] overflow-y-auto sm:max-w-lg'}
            >
                <DialogHeader>
                    <DialogTitle>{title}</DialogTitle>
                    {description && <DialogDescription render={<div/>}>{description}</DialogDescription>}
                </DialogHeader>
                <form noValidate onSubmit={handleSubmit} className="grid gap-4">
                    {error && (
                        <div role="alert"
                             className="rounded-lg border border-destructive/50 bg-destructive/10 p-3 text-xs font-medium text-destructive animate-in fade-in">
                            {error}
                        </div>
                    )}
                    {children}
                    <DialogFooter>
                        <DialogClose disabled={submitting} render={<Button type="button" variant="outline"/>}>
                            {cancelLabel}
                        </DialogClose>
                        <Button type="submit" variant={submitVariant} disabled={submitting || submitDisabled}>
                            {submitting ? (
                                <>
                                    <SpinnerIcon className="h-3.5 w-3.5"/>
                                    <span>{pendingLabel}</span>
                                </>
                            ) : (
                                <span>{submitLabel}</span>
                            )}
                        </Button>
                    </DialogFooter>
                </form>
            </DialogContent>
        </Dialog>
    );
}
