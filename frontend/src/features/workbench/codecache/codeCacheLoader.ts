import {getCodeCacheEvents} from '@/lib/api/codeCache.ts';
import type {CodeCacheEventInfo} from '@/lib/api/types.ts';
import {createSessionLoader} from '@/features/workbench/loaderUtils.ts';

export const CODE_CACHE_ROUTE_ID = 'code-cache';

export type CodeCacheLoaderData = {
    data: CodeCacheEventInfo[];
};

export const codeCacheLoader = createSessionLoader(async ({
                                                              workspaceId,
                                                              sessionId,
                                                              request
                                                          }): Promise<CodeCacheLoaderData> => {
        const data = await getCodeCacheEvents(workspaceId, sessionId, request.signal);
        return {data};
    },
);