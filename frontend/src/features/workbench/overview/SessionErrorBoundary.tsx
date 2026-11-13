import {useNavigate, useParams, useRevalidator, useRouteError} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {classifySessionError} from './sessionLoader.ts';

export default function SessionErrorBoundary() {
    const navigate = useNavigate();
    const revalidate = useRevalidator();
    const error = useRouteError();
    const {workspaceId} = useParams();

    const backToSessions = () =>
        navigate(`/workspaces/${encodeURIComponent(workspaceId ?? '')}/sessions`);

    if (revalidate.state !== 'idle') {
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
                status={{state: 'error', message, onRetry: () => revalidate.revalidate()}}
                onBack={backToSessions}
                backLabel="Back to Sessions"
                showRetry={retryable}
            />
        </div>
    );
}
