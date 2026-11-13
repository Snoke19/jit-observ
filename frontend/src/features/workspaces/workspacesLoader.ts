import type {LoaderFunctionArgs} from 'react-router';
import type {WorkspaceSummary} from '@/lib/api';
import {listWorkspaces} from '@/lib/api';
import {formatApiRequestError} from '@/lib/api/errors';

export type WorkspacesLoaderData = {
    workspaces: WorkspaceSummary[] | null;
    error: string | null;
};

let inflight: Promise<WorkspaceSummary[]> | null = null;

export function loadWorkspaceCollection(signal?: AbortSignal): Promise<WorkspaceSummary[]> {
    inflight ??= listWorkspaces(signal).finally(() => {
        inflight = null;
    });
    return inflight;
}

export async function workspacesLoader({request}: LoaderFunctionArgs): Promise<WorkspacesLoaderData> {
    try {
        return {workspaces: await listWorkspaces(request.signal), error: null};
    } catch (error) {
        if (request.signal.aborted) throw error;
        return {workspaces: null, error: formatApiRequestError('Failed to load workspaces', error)};
    }
}
