import {useParams} from 'react-router';
import {sessionPath} from '@/lib/router/sessionPath.ts';
import RouteErrorPanel from "@/features/workbench/RouteErrorPanel.tsx";

export default function SessionWorkbenchErrorBoundary() {
    const {workspaceId} = useParams();

    return (
        <RouteErrorPanel
            action="load parser info"
            loadingText="Loading session..."
            backTo={sessionPath(workspaceId ?? '')}
            backLabel="Back to Sessions"
        />
    );
}
