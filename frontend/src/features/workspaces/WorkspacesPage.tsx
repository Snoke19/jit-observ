import {useLoaderData, useNavigate, useRevalidator} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import WorkspaceTable from './WorkspaceTable.tsx';
import type {WorkspacesLoaderData} from './workspacesLoader.ts';

export default function WorkspacesPage() {
    const navigate = useNavigate();
    const revalidate = useRevalidator();
    const {workspaces, error} = useLoaderData() as WorkspacesLoaderData;

    return (
        <PageContainer>
            <WorkspaceTable
                workspaces={workspaces ?? []}
                loading={revalidate.state !== 'idle'}
                loadError={error}
                onRetry={() => revalidate.revalidate()}
                onOpenWorkspace={(workspace) =>
                    navigate(`/workspaces/${encodeURIComponent(workspace.id)}/sessions`)
                }
            />
        </PageContainer>
    );
}
