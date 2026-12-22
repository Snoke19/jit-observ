import {useParams} from 'react-router';
import {sessionPath} from '@/lib/router/sessionPath.ts';
import RouteErrorPanel from "../RouteErrorPanel.tsx";

export default function HistogramErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <RouteErrorPanel
            action="load the histogram"
            loadingText="Loading histogram..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}
