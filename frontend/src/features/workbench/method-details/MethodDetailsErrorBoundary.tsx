import {useParams} from 'react-router';
import {sessionPath} from '@/lib/router/sessionPath.ts';
import RouteErrorPanel from "@/features/workbench/RouteErrorPanel.tsx";

export default function MethodDetailsErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <RouteErrorPanel
            action="load method details"
            loadingText="Loading method details..."
            backTo={`${sessionPath(workspaceId ?? '', sessionId)}/methods`}
            backLabel="Back to Methods"
        />
    );
}
