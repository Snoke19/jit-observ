import type {CompiledMethodInfo} from "@/lib/api/types.ts";
import {getCompiledMethod} from "@/lib/api/methods.ts";
import {createRouteLoader} from '@/features/workbench/loaderUtils.ts';

export type MethodLoaderData = { method: CompiledMethodInfo };

export const methodLoader = createRouteLoader({
    requiredParams: ['workspaceId', 'sessionId', 'methodId'],
    missingParamsMessage: 'Missing workspace, session or method id.',
    fetchRouteData: async ({workspaceId, sessionId, methodId, request}): Promise<MethodLoaderData> => {
        const method = await getCompiledMethod(workspaceId, sessionId, methodId, request.signal);
        return {method};
    },
});
