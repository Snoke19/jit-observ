import {useState} from 'react';
import {Outlet, useParams} from 'react-router';
import type {SessionLoadedInfo} from '@/features/workbench/hooks/useSessionWorkbench.ts';
import type {WorkspaceSummary} from '@/lib/api';
import {WorkspaceBreadcrumb} from './WorkspaceBreadcrumb.tsx';
import {useWorkspaces} from './workspaces-context.ts';
import type {WorkspaceOutletContext} from './workspace-outlet-context.ts';

/**
 * Uses cached workspace metadata when available; the provider loads the
 * collection on a fresh page load so the name resolves after a browser
 * refresh. The ID-shaped fallback only shows for IDs missing from the API.
 */
export default function WorkspaceLayout() {
    const {workspaceId, sessionId} = useParams();
    const {workspaces} = useWorkspaces();
    const [detailsSession, setDetailsSession] = useState<SessionLoadedInfo | null>(null);

    const workspace: WorkspaceSummary = workspaces.find((candidate) => candidate.id === workspaceId) ?? {
        id: workspaceId ?? '',
        name: workspaceId ?? 'Workspace',
        description: null,
        createdAt: '',
        sessionCount: 0,
    };

    const loadedSessionName =
        detailsSession && sessionId
        && detailsSession.workspaceId === workspace.id
        && detailsSession.id === sessionId
            ? detailsSession.name
            : null;

    const context: WorkspaceOutletContext = {
        workspace,
        onSessionLoaded: setDetailsSession,
    };

    return (
        <div className="flex min-h-0 flex-1 flex-col">
            <div className="border-b bg-muted/50 px-4 py-2 font-mono text-xs">
                <WorkspaceBreadcrumb workspace={workspace} sessionName={loadedSessionName}/>
            </div>
            <Outlet context={context}/>
        </div>
    );
}
