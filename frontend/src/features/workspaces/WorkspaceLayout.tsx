import {Outlet, useNavigate, useParams} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {useSessionRouteData} from '@/features/workbench/overview/sessionLoader.ts';
import type {WorkspaceSummary} from '@/lib/api';
import {WorkspaceBreadcrumb} from './WorkspaceBreadcrumb.tsx';
import {useWorkspaces} from './workspaces-context.ts';
import type {WorkspaceOutletContext} from './workspace-outlet-context.ts';

export default function WorkspaceLayout() {
    const {workspaceId} = useParams();
    const navigate = useNavigate();
    const {workspaces, loading, loadError, onRetryWorkspaces} = useWorkspaces();

    const workspace: WorkspaceSummary | undefined = workspaces.find(
        (candidate) => candidate.id === workspaceId,
    );

    const sessionName = useSessionRouteData()?.session?.name ?? null;

    if (!workspace) {
        return (
            <div className="flex min-h-0 flex-1 items-center justify-center p-4">
                <WorkspaceFallback
                    loading={loading}
                    loadError={loadError}
                    onRetry={onRetryWorkspaces}
                    onBack={() => navigate('/workspaces')}
                />
            </div>
        );
    }

    const context: WorkspaceOutletContext = {workspace};

    return (
        <div className="flex min-h-0 flex-1 flex-col">
            <div className="border-b bg-muted/50 px-4 py-2 font-mono text-xs">
                <WorkspaceBreadcrumb workspace={workspace} sessionName={sessionName}/>
            </div>
            <Outlet context={context}/>
        </div>
    );
}

type WorkspaceFallbackProps = {
    loading: boolean;
    loadError: string | null;
    onRetry: () => void;
    onBack: () => void;
};

function WorkspaceFallback({loading, loadError, onRetry, onBack}: WorkspaceFallbackProps) {
    if (loading) {
        return <ListStatus status={{state: 'loading', loadingText: 'Loading workspace...'}}/>;
    }

    if (loadError) {
        return (
            <ListStatus status={{state: 'error', message: loadError, onRetry}} onBack={onBack}/>
        );
    }

    return (
        <ListStatus status={{state: 'error', message: 'Workspace not found.', onRetry}} onBack={onBack}
                    showRetry={false}/>
    );
}
