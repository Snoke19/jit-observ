import {useLoaderData, useRevalidator} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import WorkspaceTable from './WorkspaceTable.tsx';
import {workspacesLoader} from './workspacesLoader.ts';

export default function WorkspacesPage() {
    const revalidate = useRevalidator();
    const workspaces = useLoaderData<typeof workspacesLoader>();

    return (
        <PageContainer>
            <WorkspaceTable
                workspaces={workspaces}
                refreshing={revalidate.state !== 'idle'}
            />
        </PageContainer>
    );
}
