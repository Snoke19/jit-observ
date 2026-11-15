import {useLoaderData, useNavigate, useRevalidator} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import WorkspaceTable from './WorkspaceTable.tsx';
import {workspacesLoader} from './workspacesLoader.ts';

export default function WorkspacesPage() {
    const navigate = useNavigate();
    const revalidate = useRevalidator();
    const {workspaces, error} = useLoaderData<typeof workspacesLoader>();

    return (
        <PageContainer>
            <WorkspaceTable
                workspaces={workspaces ?? []}
                refreshing={revalidate.state !== 'idle'}
                loadError={error}
                onRetry={() => revalidate.revalidate()}
                onOpenWorkspace={(workspace) => navigate(sessionPath(workspace.id))}
            />
        </PageContainer>
    );
}
