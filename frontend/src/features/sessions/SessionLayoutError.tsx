import {ArrowLeft, RotateCcw} from 'lucide-react';
import {useNavigate, useRevalidator, useRouteError} from 'react-router';
import {Button} from '@/components/ui/button.tsx';
import ErrorView from '@/components/common/status-panel/ErrorView.tsx';
import {classifyLoaderError} from '@/features/workbench/loaderError.ts';
import {WorkspaceNotFoundError} from '@/features/sessions/sessionsLoader.ts';

export function SessionLayoutErrorBoundary() {
    const navigate = useNavigate();
    const {revalidate} = useRevalidator();
    const error = useRouteError();

    const notFound = error instanceof WorkspaceNotFoundError;
    const {title, description, retryable} = notFound
        ? {
            title: 'Workspace not found.',
            description: 'This URL does not match an existing workspace.',
            retryable: false,
        }
        : classifyLoaderError(error, 'load sessions');

    return (
        <div className="flex min-h-0 flex-1 items-center justify-center p-4">
            <ErrorView
                title={title}
                description={description}
                actions={
                    <>
                        <Button type="button" variant="outline" onClick={() => navigate('/workspaces')}>
                            <ArrowLeft data-icon="inline-start"/> Back to Workspaces
                        </Button>
                        {retryable && (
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