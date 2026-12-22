import {useParams} from 'react-router';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import LoaderErrorPanel from '@/features/workbench/LoaderErrorPanel.tsx';

export default function CodeCacheErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <LoaderErrorPanel
            action="load the code cache events"
            loadingText="Loading code cache events..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}