import {useLoaderData, useNavigate, useParams, useRevalidator} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import {sessionPath} from './sessionPath.ts';
import SessionTable from './SessionTable.tsx';
import type {SessionListResponse} from '@/lib/api';

export default function SessionsPage() {
    const navigate = useNavigate();
    const revalidate = useRevalidator();
    const {workspaceId} = useParams();
    const {sessions} = useLoaderData() as SessionListResponse;

    return (
        <PageContainer>
            <SessionTable
                key={workspaceId}
                workspaceId={workspaceId ?? ''}
                sessions={sessions}
                loading={revalidate.state !== 'idle'}
                onOpenSession={(session) =>
                    navigate(sessionPath(workspaceId ?? '', session.id))
                }
            />
        </PageContainer>
    );
}
