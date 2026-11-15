import {useLoaderData, useParams, useRevalidator} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import {sessionsLoader} from './sessionsLoader.ts';
import SessionTable from './SessionTable.tsx';

export default function SessionsPage() {
    const revalidate = useRevalidator();
    const {workspaceId} = useParams();
    const {sessions} = useLoaderData<typeof sessionsLoader>();

    if (!workspaceId) {
        throw new Error('Missing workspaceId route parameter');
    }

    return (
        <PageContainer>
            <SessionTable
                key={workspaceId}
                workspaceId={workspaceId}
                sessions={sessions}
                refreshing={revalidate.state !== 'idle'}
            />
        </PageContainer>
    );
}
