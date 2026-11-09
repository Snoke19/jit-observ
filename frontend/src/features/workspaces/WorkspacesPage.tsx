import {useNavigate} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import WorkspaceTable from './WorkspaceTable.tsx';
import {useWorkspaces} from './workspaces-context.ts';

/** Route page for /workspaces — the workspace list. */
export default function WorkspacesPage() {
    const navigate = useNavigate();
    const {
        workspaces,
        onWorkspacesChange,
        loading,
        loadError,
        onRetryWorkspaces,
        onWorkspaceDeleted,
    } = useWorkspaces();

    return (
        <PageContainer>
            <WorkspaceTable
                workspaces={workspaces}
                onWorkspacesChange={onWorkspacesChange}
                loading={loading}
                loadError={loadError}
                onRetry={onRetryWorkspaces}
                onDeleted={onWorkspaceDeleted}
                onOpenWorkspace={(workspace) =>
                    navigate(`/workspaces/${encodeURIComponent(workspace.id)}/sessions`)
                }
            />
        </PageContainer>
    );
}
