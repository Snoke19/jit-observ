import {ArrowLeft, RotateCcw} from 'lucide-react';
import {useNavigate, useRevalidator, useRouteError} from 'react-router';
import {Button} from '@/components/ui/button.tsx';
import ErrorView from '@/components/common/status-panel/ErrorView.tsx';
import {WorkspaceNotFoundError} from '@/features/sessions/sessionsLoader.ts';
import {formatApiErrorDetail} from "@/lib/api/errors.ts";

export function WorkspaceLayoutErrorBoundary() {
    const navigate = useNavigate();
    const {revalidate} = useRevalidator();
    const error = useRouteError();

    const notFound = error instanceof WorkspaceNotFoundError;

    return (
        <div className="flex min-h-0 flex-1 items-center justify-center p-4">
            <ErrorView
                title={notFound ? 'Workspace not found.' : 'Failed to load sessions'}
                description={notFound
                    ? 'This URL does not match an existing workspace.'
                    : formatApiErrorDetail(error)}
                actions={
                    <>
                        <Button type="button" variant="outline" onClick={() => navigate('/workspaces')}>
                            <ArrowLeft data-icon="inline-start"/> Back to Workspaces
                        </Button>
                        {!notFound && (
                            <Button type="button" onClick={() => revalidate()}>
                                <RotateCcw data-icon="inline-start"/> Retry
                            </Button>
                        )}
                    </>
                }
            />
        </div>
    );
}