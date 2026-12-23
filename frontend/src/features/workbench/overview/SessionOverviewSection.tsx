import {useParams, useRouteLoaderData} from 'react-router';
import {SessionOverviewView} from './views/SessionOverviewView.tsx';
import {SESSION_ROUTE_ID, type SessionLoaderData} from './sessionLoader.ts';

export function SessionOverviewSection() {
    const {sessionId} = useParams();
    const {session, parser} = useRouteLoaderData(SESSION_ROUTE_ID) as SessionLoaderData;

    if (!sessionId) {
        throw new Error('Missing session id.');
    }

    return <SessionOverviewView sessionId={sessionId} session={session} parser={parser}/>;
}
