import {useParams} from 'react-router';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import LoaderErrorPanel from '@/features/workbench/LoaderErrorPanel.tsx';

export default function MethodDetailsErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <LoaderErrorPanel
            action="load method details"
            loadingText="Loading method details..."
            backTo={`${sessionPath(workspaceId ?? '', sessionId)}/methods`}
            backLabel="Back to Methods"
        />
    );
}
