import {useRevalidator, useRouteLoaderData} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import {SESSIONS_ROUTE_ID, type SessionsLoaderData} from './sessionsLoader.ts';
import SessionTable from './SessionTable.tsx';

export default function SessionsPage() {
    const revalidate = useRevalidator();
    const {workspace, sessions} = useRouteLoaderData(SESSIONS_ROUTE_ID) as SessionsLoaderData;

    return (
        <PageContainer>
            <SessionTable
                key={workspace.id}
                workspaceId={workspace.id}
                sessions={sessions}
                refreshing={revalidate.state !== 'idle'}
            />
        </PageContainer>
    );
}
