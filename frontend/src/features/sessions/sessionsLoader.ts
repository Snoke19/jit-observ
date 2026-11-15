import type {LoaderFunctionArgs} from 'react-router';
import type {SessionListResponse, SessionSummary, WorkspaceSummary} from '@/lib/api/types.ts';
import {listSessions} from '@/lib/api/sessions.ts';
import {ApiError} from '@/lib/api/client.ts';

export const SESSIONS_ROUTE_ID = 'sessions';

export type SessionsLoaderData = {
    workspace: Pick<WorkspaceSummary, 'id' | 'name'>;
    sessions: SessionSummary[];
};

export class WorkspaceNotFoundError extends Error {
    constructor(workspaceId: string) {
        super(`Workspace ${workspaceId} does not exist.`);
        this.name = 'WorkspaceNotFoundError';
    }
}

export async function sessionsLoader({params, request}: LoaderFunctionArgs): Promise<SessionsLoaderData> {
    const workspaceId = params.workspaceId;
    if (!workspaceId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace id.', 400);
    }

    let response: SessionListResponse;
    try {
        response = await listSessions(workspaceId, request.signal);
    } catch (error) {
        if (error instanceof ApiError && error.code === 'WORKSPACE_NOT_FOUND') {
            throw new WorkspaceNotFoundError(workspaceId);
        }
        throw error;
    }

    if (response.workspaceName === null) {
        throw new WorkspaceNotFoundError(workspaceId);
    }

    return {
        workspace: {id: workspaceId, name: response.workspaceName},
        sessions: response.sessions,
    };
}
