import type {ReactNode} from 'react';
import {ArrowLeft, CircleAlert, Loader2Icon, RotateCcw} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia,} from '@/components/ui/empty.tsx';
import type {ListStatusState} from './list-status.ts';

type ListStatusProps = {
    status: ListStatusState;
    emptyContent?: ReactNode;
    noResultsContent?: ReactNode;
    onBack?: () => void;
    backLabel?: string;
    showRetry?: boolean;
};

function assertNever(value: never): never {
    throw new Error(`Unhandled list status: ${JSON.stringify(value)}`);
}

export default function ListStatus({
                                       status,
                                       emptyContent,
                                       noResultsContent,
                                       onBack,
                                       backLabel = 'Back to Workspaces',
                                       showRetry = true
                                   }: ListStatusProps) {
    switch (status.state) {
        case 'loading':
            return (
                <div role="status"
                     className="flex items-center justify-center gap-1.5 p-4 text-sm text-muted-foreground">
                    <Loader2Icon aria-hidden="true" className="size-4.5 animate-spin text-primary"/>
                    <span>{status.loadingText}</span>
                </div>
            );

        case 'error':
            return (
                <Empty role="alert">
                    <EmptyHeader>
                        <EmptyMedia variant="icon" className="bg-destructive/10 text-destructive">
                            <CircleAlert aria-hidden="true"/>
                        </EmptyMedia>
                        <EmptyDescription>{status.message}</EmptyDescription>
                    </EmptyHeader>
                    <EmptyContent>
                        <div className="flex flex-wrap items-center justify-center gap-2">
                            {onBack && (
                                <Button type="button" variant="outline" onClick={onBack}>
                                    <ArrowLeft data-icon="inline-start"/> {backLabel}
                                </Button>
                            )}
                            {showRetry && <Button type="button" onClick={status.onRetry}>
                                <RotateCcw data-icon="inline-start"/> Retry
                            </Button>}
                        </div>
                    </EmptyContent>
                </Empty>
            );

        case 'empty':
            return <>{emptyContent ?? null}</>;

        case 'no-results':
            return <>{noResultsContent ?? null}</>;

        case 'ready':
            return null;

        default:
            return assertNever(status);
    }
}
