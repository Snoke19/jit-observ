import type {LoaderFunctionArgs} from 'react-router';
import type {SessionListResponse, WorkspaceSummary} from '@/lib/api';
import {ApiError, listSessions} from '@/lib/api';
import {loadWorkspaceCollection} from '@/features/workspaces/workspacesLoader.ts';

export class WorkspaceNotFoundError extends Error {
    constructor(workspaceId: string) {
        super(`Workspace ${workspaceId} does not exist.`);
        this.name = 'WorkspaceNotFoundError';
    }
}

export class WorkspaceResolveError extends Error {
    constructor(cause: unknown) {
        super('Failed to resolve the workspace.', {cause});
        this.name = 'WorkspaceResolveError';
    }
}

export type WorkspaceContextLoaderData = {
    workspace: WorkspaceSummary;
};

export async function workspaceContextLoader({
                                                 params,
                                                 request
                                             }: LoaderFunctionArgs): Promise<WorkspaceContextLoaderData> {
    const workspaceId = params.workspaceId;
    if (!workspaceId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace id.', 400);
    }

    const collection = await loadWorkspaceCollection(request.signal).catch((error: unknown) => {
        throw new WorkspaceResolveError(error);
    });
    const workspace = collection.find((candidate) => candidate.id === workspaceId);
    if (!workspace) {
        throw new WorkspaceNotFoundError(workspaceId);
    }

    return {workspace};
}

export async function sessionsLoader({params, request}: LoaderFunctionArgs): Promise<SessionListResponse> {
    const workspaceId = params.workspaceId;
    if (!workspaceId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace id.', 400);
    }

    const collection = await loadWorkspaceCollection(request.signal);
    if (!collection.some((workspace) => workspace.id === workspaceId)) {
        throw new WorkspaceNotFoundError(workspaceId);
    }

    return listSessions(workspaceId, request.signal);
}
