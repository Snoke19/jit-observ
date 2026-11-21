import type {LoaderFunctionArgs} from 'react-router';
import type {CompiledMethodsReport, PackageOption} from "@/lib/api/types.ts";
import {ApiError} from "@/lib/api/client.ts";
import {getCompiledMethods, getMethodPackages} from "@/lib/api/methods.ts";

export type MethodsLoaderData =
    | { kind: 'report'; report: CompiledMethodsReport; packages: PackageOption[] }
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
        const [report, packages] = await Promise.all([
            getCompiledMethods(workspaceId, sessionId, request.signal, packageFilter, search),
            getMethodPackages(workspaceId, sessionId, request.signal),
        ]);
        return {kind: 'report', report, packages};
    } catch (error) {
        if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
            return {kind: 'unavailable'};
        }
        throw error;
    }
}
