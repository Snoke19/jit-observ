import {useLoaderData, useNavigate, useParams, useRevalidator} from 'react-router';
import {PageContainer} from '@/app/layout/PageContainer.tsx';
import SessionTable from './SessionTable.tsx';
import type {SessionSummary} from '@/lib/api';

export default function SessionsPage() {
    const navigate = useNavigate();
    const revalidate = useRevalidator();
    const {workspaceId} = useParams();
    const sessions = useLoaderData() as SessionSummary[];

    return (
        <PageContainer>
            <SessionTable
                key={workspaceId}
                workspaceId={workspaceId ?? ''}
                sessions={sessions}
                loading={revalidate.state !== 'idle'}
                onOpenSession={(session) =>
                    navigate(
                        `/workspaces/${encodeURIComponent(workspaceId ?? '')}/sessions/${encodeURIComponent(session.id)}`,
                    )
                }
            />
        </PageContainer>
    );
}
