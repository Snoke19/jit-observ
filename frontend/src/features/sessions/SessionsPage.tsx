import {useNavigate} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import {useWorkspaceOutletContext} from '@/features/workspaces/workspace-outlet-context.ts';
import {useWorkspaces} from '@/features/workspaces/workspaces-context.ts';
import SessionTable from './SessionTable.tsx';

/** Route page for /workspaces/:workspaceId/sessions — the session list. */
export default function SessionsPage() {
    const navigate = useNavigate();
    const {workspace} = useWorkspaceOutletContext();
    const {sessionsForWorkspace, onSessionsChange} = useWorkspaces();

    return (
        <PageContainer>
            <SessionTable
                key={workspace.id}
                workspaceId={workspace.id}
                sessions={sessionsForWorkspace(workspace.id)}
                onSessionsChange={(updater) => onSessionsChange(workspace.id, updater)}
                onOpenSession={(session) =>
                    navigate(
                        `/workspaces/${encodeURIComponent(workspace.id)}/sessions/${encodeURIComponent(session.id)}`,
                    )
                }
            />
        </PageContainer>
    );
}
