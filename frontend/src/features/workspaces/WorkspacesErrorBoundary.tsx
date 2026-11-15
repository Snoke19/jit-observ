import {RotateCcw} from 'lucide-react';
import {useRevalidator, useRouteError} from 'react-router';
import {Button} from '@/components/ui/button.tsx';
import ErrorView from '@/components/common/status-panel/ErrorView.tsx';
import {formatApiErrorDetail} from "@/lib/api/errors.ts";

export default function WorkspacesErrorBoundary() {
    const {revalidate} = useRevalidator();
    const error = useRouteError();

    return (
        <div className="flex min-h-0 flex-1 items-center justify-center p-4">
            <ErrorView
                title="Failed to load workspaces"
                description={formatApiErrorDetail(error)}
                actions={
                    <Button type="button" onClick={() => revalidate()}>
                        <RotateCcw data-icon="inline-start"/> Retry
                    </Button>
                }
            />
        </div>
    );
}
