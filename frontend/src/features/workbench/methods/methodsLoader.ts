import type {LoaderFunctionArgs} from 'react-router';
import type {CompiledMethodsReport} from "@/lib/api/types.ts";
import {ApiError} from "@/lib/api/client.ts";
import {getCompiledMethods} from "@/lib/api/methods.ts";

export const METHODS_ROUTE_ID = 'methods';

export type MethodsLoaderData =
    | { kind: 'report'; report: CompiledMethodsReport }
    | { kind: 'unavailable' };

export async function methodsLoader({params, request}: LoaderFunctionArgs): Promise<MethodsLoaderData> {
    const {workspaceId, sessionId} = params;
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }

    const searchParams = new URL(request.url).searchParams;
    const packageFilter = searchParams.get('packageFilter') ?? undefined;
    const search = searchParams.get('search') ?? undefined;

    try {
        const report = await getCompiledMethods(workspaceId, sessionId, request.signal, packageFilter, search);
        return {kind: 'report', report};
    } catch (error) {
        if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
            return {kind: 'unavailable'};
        }
        throw error;
    }
}
