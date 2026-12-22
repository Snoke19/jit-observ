import {useParams} from 'react-router';
import {sessionPath} from '@/lib/router/sessionPath.ts';
import RouteErrorPanel from "@/features/workbench/RouteErrorPanel.tsx";

export default function CompilationTimelineErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <RouteErrorPanel
            action="load the compilation timeline"
            loadingText="Loading compilation timeline..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}
