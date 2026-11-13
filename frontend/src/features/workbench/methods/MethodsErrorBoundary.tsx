import {useParams} from 'react-router';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import LoaderErrorPanel from '@/features/workbench/LoaderErrorPanel.tsx';

export default function MethodsErrorBoundary() {
    const {workspaceId, sessionId} = useParams();

    return (
        <LoaderErrorPanel
            action="load compiled methods"
            loadingText="Loading compiled methods..."
            backTo={sessionPath(workspaceId ?? '', sessionId)}
            backLabel="Back to Overview"
        />
    );
}
