import {apiFetch, NoContentSchema} from './client';
import {
    type WorkspaceRequest,
    type WorkspaceSummary,
    WorkspaceSummaryArraySchema,
    WorkspaceSummarySchema,
} from './types';

const workspacesPath = '/api/workspaces';

function workspacePath(id: string): string {
    return `${workspacesPath}/${encodeURIComponent(id)}`;
}

export function listWorkspaces(signal?: AbortSignal): Promise<WorkspaceSummary[]> {
    return apiFetch(workspacesPath, WorkspaceSummaryArraySchema, {signal});
}

/** Creates a workspace. The server validates the request and assigns its ID. */
export function createWorkspace(request: WorkspaceRequest): Promise<WorkspaceSummary> {
    return apiFetch(workspacesPath, WorkspaceSummarySchema, {
        method: 'POST',
        body: request,
    });
}

/** Replaces the mutable fields; omitting description clears it. */
export function updateWorkspace(id: string, request: WorkspaceRequest): Promise<WorkspaceSummary> {
    return apiFetch(workspacePath(id), WorkspaceSummarySchema, {
        method: 'PUT',
        body: request,
    });
}

/** Deletes the workspace, its sessions, and persisted reports. Expects HTTP 204. */
export function deleteWorkspace(id: string): Promise<void> {
    return apiFetch(workspacePath(id), NoContentSchema, {method: 'DELETE'});
}
