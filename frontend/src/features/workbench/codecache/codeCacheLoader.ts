import type {LoaderFunctionArgs} from 'react-router';
import {ApiError} from '@/lib/api/client.ts';
import {getCodeCacheEvents} from '@/lib/api/codeCache.ts';
import type {CodeCacheEventInfo} from '@/lib/api/types.ts';

export const CODE_CACHE_ROUTE_ID = 'code-cache';

export type CodeCacheLoaderData = {
    data: CodeCacheEventInfo[];
};

export async function codeCacheLoader({params, request}: LoaderFunctionArgs): Promise<CodeCacheLoaderData> {
    const {workspaceId, sessionId} = params;
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }

    const data = await getCodeCacheEvents(workspaceId, sessionId, request.signal);
    return {data};
}