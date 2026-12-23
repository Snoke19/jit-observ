import {getCodeCacheEvents} from '@/lib/api/codeCache.ts';
import type {CodeCacheEventInfo} from '@/lib/api/types.ts';
import {createRouteLoader} from '@/features/workbench/loaderUtils.ts';

export const CODE_CACHE_ROUTE_ID = 'code-cache';

export type CodeCacheLoaderData = {
    data: CodeCacheEventInfo[];
};

export const codeCacheLoader = createRouteLoader({
    requiredParams: ['workspaceId', 'sessionId'],
    missingParamsMessage: 'Missing workspace or session id.',
    fetchRouteData: async ({workspaceId, sessionId, request}): Promise<CodeCacheLoaderData> => {
        const data = await getCodeCacheEvents(workspaceId, sessionId, request.signal);
        return {data};
    },
});
