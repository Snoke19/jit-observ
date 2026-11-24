import {ArrowLeft, RotateCcw} from 'lucide-react';
import {useNavigate, useRevalidator, useRouteError} from 'react-router';
import {Button} from '@/components/ui/button.tsx';
import ErrorView from '@/components/common/status-panel/ErrorView.tsx';
import RouteLoading from '@/app/layout/RouteLoading.tsx';
import {classifyLoaderError} from '@/lib/router/loaderError.ts';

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
        return <RouteLoading label={loadingText}/>;
    }

    const {title, description, retryable} = classifyLoaderError(error, action);

    return (
        <div className="flex min-h-0 flex-1 items-center justify-center p-4">
            <ErrorView
                title={title}
                description={description}
                actions={
                    <>
                        <Button type="button" variant="outline" onClick={() => navigate(backTo)}>
                            <ArrowLeft data-icon="inline-start"/> {backLabel}
                        </Button>
                        {retryable && (
                            <Button type="button" onClick={() => revalidate.revalidate()}>
                                <RotateCcw data-icon="inline-start"/> Retry
                            </Button>
                        )}
                    </>
                }
            />
        </div>
    );
}
