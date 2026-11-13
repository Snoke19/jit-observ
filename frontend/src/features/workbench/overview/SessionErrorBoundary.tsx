import {useNavigate, useParams, useRevalidator, useRouteError} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {classifySessionError} from './sessionLoader.ts';

/**
 * Route-level error boundary for the session workbench: renders inside the
 * workspace layout, so the app shell and the workspace breadcrumb stay
 * visible while only the workbench content is replaced.
 */
export default function SessionErrorBoundary() {
    const navigate = useNavigate();
    const revalidator = useRevalidator();
    const error = useRouteError();
    const {workspaceId} = useParams();

    const backToSessions = () =>
        navigate(`/workspaces/${encodeURIComponent(workspaceId ?? '')}/sessions`);

    if (revalidator.state !== 'idle') {
        return (
            <div className="flex min-h-0 flex-1 items-center justify-center p-4">
                <ListStatus status={{state: 'loading', loadingText: 'Loading session...'}}/>
            </div>
        );
    }

    const {message, retryable} = classifySessionError(error);

    return (
        <div className="flex min-h-0 flex-1 items-center justify-center p-4">
            <ListStatus
                status={{state: 'error', message, onRetry: () => revalidator.revalidate()}}
                onBack={backToSessions}
                backLabel="Back to Sessions"
                showRetry={retryable}
            />
        </div>
    );
}
