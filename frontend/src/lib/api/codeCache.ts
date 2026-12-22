import {apiFetch} from './client.ts';
import {CodeCacheEventInfoArraySchema} from './types.ts';

export function getCodeCacheEvents(workspaceId: string,
                                   sessionId: string,
                                   signal?: AbortSignal) {
    const path = `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/code-cache`;
    return apiFetch(path, CodeCacheEventInfoArraySchema, {signal});
}