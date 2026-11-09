import {apiFetch, isWorkspace, isWorkspaceSummaryArray} from './client';
import type {WorkspaceRequest, WorkspaceSummary} from './types';

export function listWorkspaces(signal?: AbortSignal): Promise<WorkspaceSummary[]> {
    return apiFetch<WorkspaceSummary[]>('/api/workspaces', {
        signal,
        validate: isWorkspaceSummaryArray,
    });
}

/**
 * Creates a workspace with a server-generated id/createdAt. 201 on success;
 * 400 INVALID_REQUEST on blank/oversize name|description; 409
 * WORKSPACE_NAME_CONFLICT when the trimmed name already exists.
 */
export function createWorkspace(request: WorkspaceRequest): Promise<WorkspaceSummary> {
    return apiFetch<WorkspaceSummary>('/api/workspaces', {
        method: 'POST',
        body: request,
        validate: isWorkspace,
    });
}

/**
 * Full PUT replacing the mutable fields (omitted description clears it).
 * 400 on validation violations, 404 WORKSPACE_NOT_FOUND when absent, 409
 * WORKSPACE_NAME_CONFLICT on rename to an existing name.
 */
export function updateWorkspace(
    id: string,
    request: WorkspaceRequest,
): Promise<WorkspaceSummary> {
    return apiFetch<WorkspaceSummary>(`/api/workspaces/${id}`, {
        method: 'PUT',
        body: request,
        validate: isWorkspace,
    });
}

/** Deletes the workspace, its sessions, and persisted reports. 204 on success. */
export function deleteWorkspace(id: string): Promise<void> {
    return apiFetch<void>(`/api/workspaces/${id}`, {method: 'DELETE'});
}
