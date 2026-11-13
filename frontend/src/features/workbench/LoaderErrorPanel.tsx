import {useNavigate, useRevalidator, useRouteError} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {classifyLoaderError} from './loader-error.ts';

type LoaderErrorPanelProps = {
    action: string;
    loadingText: string;
    backTo: string;
    backLabel: string;
};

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

    const {message, retryable} = classifyLoaderError(error, action);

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
