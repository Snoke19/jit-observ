import {useNavigate, useRevalidator, useRouteError} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {classifySessionError} from '@/features/workbench/overview/sessionLoader.ts';

type LoaderErrorPanelProps = {
    /** Completes the "Failed to …" prefix of the error message. */
    action: string;
    loadingText: string;
    backTo: string;
    backLabel: string;
};

/** Shared route-error panel for the workbench loaders. */
export default function LoaderErrorPanel({action, loadingText, backTo, backLabel}: LoaderErrorPanelProps) {
    const navigate = useNavigate();
    const revalidate = useRevalidator();
    const error = useRouteError();

    if (revalidate.state !== 'idle') {
        return (
            <div className="flex min-h-0 flex-1 items-center justify-center p-4">
                <ListStatus status={{state: 'loading', loadingText}}/>
            </div>
        );
    }

    const {message, retryable} = classifySessionError(error, action);

    return (
        <div className="flex min-h-0 flex-1 items-center justify-center p-4">
            <ListStatus
                status={{state: 'error', message, onRetry: () => revalidate.revalidate()}}
                onBack={() => navigate(backTo)}
                backLabel={backLabel}
                showRetry={retryable}
            />
        </div>
    );
}
