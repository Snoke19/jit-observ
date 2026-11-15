import {useParams} from 'react-router';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import LoaderErrorPanel from '@/features/workbench/LoaderErrorPanel.tsx';

export default function SessionWorkbenchErrorBoundary() {
    const {workspaceId} = useParams();

    return (
        <LoaderErrorPanel
            action="load parser info"
            loadingText="Loading session..."
            backTo={sessionPath(workspaceId ?? '')}
            backLabel="Back to Sessions"
        />
    );
}
