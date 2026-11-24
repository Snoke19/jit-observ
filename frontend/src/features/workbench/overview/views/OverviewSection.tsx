import {useParams, useRouteLoaderData} from 'react-router';
import {OverviewView} from './OverviewView.tsx';
import {SESSION_ROUTE_ID, type SessionLoaderData} from '../sessionLoader.ts';

export function OverviewSection() {
    const {sessionId} = useParams();
    const {session, parser} = useRouteLoaderData(SESSION_ROUTE_ID) as SessionLoaderData;

    if (!sessionId) {
        throw new Error('Missing session id.');
    }

    return <OverviewView sessionId={sessionId} session={session} parser={parser}/>;
}
