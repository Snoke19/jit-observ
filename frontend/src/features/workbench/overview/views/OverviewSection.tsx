import {useAnalysisOutletContext} from '../analysis-outlet-context.ts';
import {OverviewView} from './OverviewView.tsx';

export function OverviewSection() {
    const {sessionId, session, parser} = useAnalysisOutletContext();

    return <OverviewView sessionId={sessionId} session={session} parser={parser}/>;
}
