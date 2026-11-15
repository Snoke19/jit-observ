import type {LoaderFunctionArgs} from 'react-router';
import type {CompiledMethodsReport} from "@/lib/api/types.ts";
import {ApiError} from "@/lib/api/client.ts";
import {getCompiledMethods} from "@/lib/api/methods.ts";

export type MethodsLoaderData =
    | { kind: 'report'; report: CompiledMethodsReport }
    | { kind: 'unavailable' };

export async function methodsLoader({params, request}: LoaderFunctionArgs): Promise<MethodsLoaderData> {
    const {workspaceId, sessionId} = params;
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }

    try {
        return {kind: 'report', report: await getCompiledMethods(workspaceId, sessionId, request.signal)};
    } catch (error) {
        if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
            return {kind: 'unavailable'};
        }
        throw error;
    }
}
