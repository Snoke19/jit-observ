import {useParams, useRouteLoaderData} from 'react-router';
import {SessionOverviewView} from './views/SessionOverviewView.tsx';
import {SESSION_ROUTE_ID, type SessionLoaderData} from './sessionLoader.ts';

export function SessionOverviewSection() {
    const {workspaceId, sessionId} = useParams();
    const {session, parser} = useRouteLoaderData(SESSION_ROUTE_ID) as SessionLoaderData;

    if (!workspaceId || !sessionId) {
        throw new Error('Missing workspace or session id.');
    }

    return <SessionOverviewView workspaceId={workspaceId} sessionId={sessionId} session={session} parser={parser}/>;
}
