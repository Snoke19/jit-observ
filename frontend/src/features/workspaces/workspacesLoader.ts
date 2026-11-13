import type {LoaderFunctionArgs} from 'react-router';
import type {WorkspaceSummary} from '@/lib/api';
import {listWorkspaces} from '@/lib/api';
import {formatApiRequestError} from '@/lib/api/errors';

export type WorkspacesLoaderData = {
    workspaces: WorkspaceSummary[] | null;
    error: string | null;
};

let inflight: { signal?: AbortSignal; promise: Promise<WorkspaceSummary[]> } | null = null;

export function loadWorkspaceCollection(signal?: AbortSignal): Promise<WorkspaceSummary[]> {
    if (inflight && inflight.signal === signal) {
        return inflight.promise;
    }

    const entry = {signal, promise: listWorkspaces(signal)};
    entry.promise.finally(() => {
        if (inflight === entry) inflight = null;
    }).catch(() => undefined);
    inflight = entry;
    return entry.promise;
}

export async function workspacesLoader({request}: LoaderFunctionArgs): Promise<WorkspacesLoaderData> {
    try {
        return {workspaces: await listWorkspaces(request.signal), error: null};
    } catch (error) {
        if (request.signal.aborted) throw error;
        return {workspaces: null, error: formatApiRequestError('Failed to load workspaces', error)};
    }
}
