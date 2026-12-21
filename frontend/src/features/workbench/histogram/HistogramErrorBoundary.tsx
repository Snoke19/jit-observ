import {useParams} from 'react-router';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import LoaderErrorPanel from '@/features/workbench/LoaderErrorPanel.tsx';

export default function HistogramErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <LoaderErrorPanel
            action="load the histogram"
            loadingText="Loading histogram..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}
