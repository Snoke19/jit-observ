import type {LoaderFunctionArgs} from 'react-router';
import {ApiError, type CompiledMethodsReport, getCompiledMethods} from '@/lib/api';

/**
 * Methods loader data: either the report, or the not-yet-parsed marker for a
 * session whose report cannot be read yet (REPORT_READ_FAILED is a supported
 * state, not a route error). Everything else throws for the boundary.
 */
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
