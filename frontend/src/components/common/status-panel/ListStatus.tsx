import type {ReactNode} from 'react';
import {ArrowLeft, CircleAlert, RotateCcw} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia,} from '@/components/ui/empty.tsx';
import {StatusPanel} from './StatusPanel.tsx';
import type {ListStatusState} from './list-status.ts';

type ListStatusProps = {
    status: ListStatusState;
    emptyContent?: ReactNode;
    noResultsContent?: ReactNode;
    onBack?: () => void;
    backLabel?: string;
};

function assertNever(value: never): never {
    throw new Error(`Unhandled list status: ${JSON.stringify(value)}`);
}

export default function ListStatus({
                                       status,
                                       emptyContent,
                                       noResultsContent,
                                       onBack,
                                       backLabel = 'Back to Workspaces'
                                   }: ListStatusProps) {
    switch (status.state) {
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
                            {status.onRetry && <Button type="button" onClick={status.onRetry}>
                                <RotateCcw data-icon="inline-start"/> Retry
                            </Button>}
                        </div>
                    </EmptyContent>
                </Empty>
            );

        case 'empty':
            return emptyContent ?? (
                <StatusPanel role="status">Nothing here yet.</StatusPanel>
            );
        case 'no-results':
            return noResultsContent ?? (
                <StatusPanel role="status">Nothing matches the current filter.</StatusPanel>
            );
        case 'ready':
            return null;

        default:
            return assertNever(status);
    }
}
