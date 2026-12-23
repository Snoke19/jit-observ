import {useParams} from 'react-router';
import {sessionPath} from '@/lib/router/sessionPath.ts';
import RouteErrorPanel from "@/features/workbench/RouteErrorPanel.tsx";

export default function CodeCacheErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <RouteErrorPanel
            action="load the code cache events"
            loadingText="Loading code cache events..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}