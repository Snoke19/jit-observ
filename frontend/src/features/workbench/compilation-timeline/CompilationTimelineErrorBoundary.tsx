import {useParams} from 'react-router';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import LoaderErrorPanel from '@/features/workbench/LoaderErrorPanel.tsx';

export default function CompilationTimelineErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <LoaderErrorPanel
            action="load the compilation timeline"
            loadingText="Loading compilation timeline..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}
