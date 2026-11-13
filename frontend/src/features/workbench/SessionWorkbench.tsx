import {Outlet, useNavigate, useParams} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {
    useWorkspaceOutletContext,
    type WorkspaceOutletContext
} from '@/features/workspaces/workspace-outlet-context.ts';
import {AnalysisSidebar} from './components/AnalysisSidebar.tsx';
import {useSessionWorkbench} from './hooks/useSessionWorkbench.ts';
import type {AnalysisOutletContext} from './analysis-outlet-context.ts';

export default function SessionWorkbench() {
    const {sessionId} = useParams();
    const {workspace, onSessionLoaded} = useWorkspaceOutletContext();
    if (!sessionId) return null;

    return (
        <SessionWorkbenchContent
            key={`${workspace.id}:${sessionId}`}
            workspaceId={workspace.id}
            sessionId={sessionId}
            onSessionLoaded={onSessionLoaded}
        />
    );
}

type SessionWorkbenchContentProps = {
    workspaceId: string;
    sessionId: string;
    onSessionLoaded: WorkspaceOutletContext['onSessionLoaded'];
};

function SessionWorkbenchContent({workspaceId, sessionId, onSessionLoaded}: SessionWorkbenchContentProps) {
    const navigate = useNavigate();
    const {state, reload} = useSessionWorkbench(workspaceId, sessionId, onSessionLoaded);

    const onBackToSessions = () =>
        navigate(`/workspaces/${encodeURIComponent(workspaceId)}/sessions`);

    if (state.status === 'loading') {
        return (
            <div className="flex min-h-0 flex-1 items-center justify-center p-4">
                <ListStatus status={{state: 'loading', loadingText: 'Loading session...'}}/>
            </div>
        );
    }

    if (state.status === 'error') {
        return (
            <div className="flex min-h-0 flex-1 items-center justify-center p-4">
                <ListStatus
                    status={{state: 'error', message: state.message, onRetry: reload}}
                    onBack={onBackToSessions}
                    backLabel="Back to Sessions"
                    showRetry={state.retryable}
                />
            </div>
        );
    }

    const outletContext: AnalysisOutletContext = {
        workspaceId,
        sessionId,
        session: state.session,
        parser: state.parser,
    };

    return (
        <div className="flex min-h-0 flex-1 flex-col lg:flex-row">
            <AnalysisSidebar workspaceId={workspaceId} sessionId={sessionId}/>
            <main className="min-w-0 flex-1 overflow-auto px-3 py-3 sm:px-4 sm:py-4">
                <div className="mx-auto flex w-full max-w-7xl flex-col gap-4">
                    <Outlet context={outletContext}/>
                </div>
            </main>
        </div>
    );
}
