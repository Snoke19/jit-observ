import type {LoaderFunctionArgs} from 'react-router';
import type {CompiledMethodInfo} from '@/lib/api/types.ts';
import {ApiError} from '@/lib/api/client.ts';
import {getCompiledMethod} from '@/lib/api/methods.ts';

export type MethodLoaderData = { method: CompiledMethodInfo };

export async function methodLoader({params, request}: LoaderFunctionArgs): Promise<MethodLoaderData> {
    const {workspaceId, sessionId, methodId} = params;
    if (!workspaceId || !sessionId || !methodId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace, session or method id.', 400);
    }

    const method = await getCompiledMethod(workspaceId, sessionId, methodId, request.signal);
    return {method};
}
