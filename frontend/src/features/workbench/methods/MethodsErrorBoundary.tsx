import {useParams} from 'react-router';
import {sessionPath} from '@/lib/router/sessionPath.ts';
import RouteErrorPanel from "@/features/workbench/RouteErrorPanel.tsx";

export default function MethodsErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <RouteErrorPanel
            action="load compiled methods"
            loadingText="Loading compiled methods..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}
