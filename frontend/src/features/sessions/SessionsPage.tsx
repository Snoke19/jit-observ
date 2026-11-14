import {useLoaderData, useNavigate, useParams, useRevalidator} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import {sessionPath} from './sessionPath.ts';
import {sessionsLoader} from './sessionsLoader.ts';
import SessionTable from './SessionTable.tsx';

export default function SessionsPage() {
    const navigate = useNavigate();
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
                loading={revalidate.state !== 'idle'}
                onOpenSession={(session) =>
                    navigate(sessionPath(workspaceId ?? '', session.id))
                }
            />
        </PageContainer>
    );
}
