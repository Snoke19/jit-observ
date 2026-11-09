import {useNavigate, useParams} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {
    useWorkspaceOutletContext,
    type WorkspaceOutletContext
} from '@/features/workspaces/workspace-outlet-context.ts';
import {useSessionWorkbench} from './hooks/useSessionWorkbench.ts';
import {OverviewView} from './views/OverviewView.tsx';

export default function SessionWorkbench() {
    const {sessionId} = useParams();
    const {workspace, onSessionLoaded} = useWorkspaceOutletContext();

    if (!sessionId) {
        return null;
    }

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

    const onBackToSessions = () => navigate(`/workspaces/${encodeURIComponent(workspaceId)}/sessions`);

    if (state.status === 'loading') {
        return (
            <PageContainer>
                <ListStatus status={{state: 'loading', loadingText: 'Loading session...'}}/>
            </PageContainer>
        );
    }

    if (state.status === 'error') {
        return (
            <PageContainer>
                <ListStatus
                    status={{state: 'error', message: state.message, onRetry: reload}}
                    onBack={onBackToSessions}
                    backLabel="Back to Sessions"
                    showRetry={!state.notFound}
                />
            </PageContainer>
        );
    }

    return (
        <PageContainer>
            <OverviewView sessionId={sessionId} session={state.session} parser={state.parser}/>
        </PageContainer>
    );
}
