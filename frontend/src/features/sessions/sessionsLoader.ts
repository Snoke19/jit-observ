import type {LoaderFunctionArgs} from 'react-router';
import type {SessionListResponse, WorkspaceSummary} from "@/lib/api/types.ts";
import {listSessions} from "@/lib/api/sessions.ts";
import {ApiError} from "@/lib/api/client.ts";

export class WorkspaceNotFoundError extends Error {
    constructor(workspaceId: string) {
        super(`Workspace ${workspaceId} does not exist.`);
        this.name = 'WorkspaceNotFoundError';
    }
}

export type WorkspaceContextLoaderData = {
    workspace: Pick<WorkspaceSummary, 'id' | 'name'>;
};

const inflightSessions = new Map<string, { signal?: AbortSignal; promise: Promise<SessionListResponse> }>();

export function loadSessionsList(workspaceId: string, signal?: AbortSignal): Promise<SessionListResponse> {
    const entry = inflightSessions.get(workspaceId);
    if (entry && entry.signal === signal) {
        return entry.promise;
    }

    const promise = listSessions(workspaceId, signal).catch((error: unknown) => {
        if (error instanceof ApiError && error.code === 'WORKSPACE_NOT_FOUND') {
            throw new WorkspaceNotFoundError(workspaceId);
        }
        throw error;
    });

    const fresh = {signal, promise};
    promise.finally(() => {
        if (inflightSessions.get(workspaceId) === fresh) {
            inflightSessions.delete(workspaceId);
        }
    }).catch(() => undefined);

    inflightSessions.set(workspaceId, fresh);
    return promise;
}

export async function workspaceContextLoader({
                                                 params,
                                                 request
                                             }: LoaderFunctionArgs): Promise<WorkspaceContextLoaderData> {
    const workspaceId = params.workspaceId;
    if (!workspaceId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace id.', 400);
    }

    const {workspaceName} = await loadSessionsList(workspaceId, request.signal);
    if (workspaceName === null) {
        throw new WorkspaceNotFoundError(workspaceId);
    }

    return {workspace: {id: workspaceId, name: workspaceName}};
}

export async function sessionsLoader({params, request}: LoaderFunctionArgs): Promise<SessionListResponse> {
    const workspaceId = params.workspaceId;
    if (!workspaceId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace id.', 400);
    }

    const response = await loadSessionsList(workspaceId, request.signal);
    if (response.workspaceName === null) {
        throw new WorkspaceNotFoundError(workspaceId);
    }

    return response;
}
