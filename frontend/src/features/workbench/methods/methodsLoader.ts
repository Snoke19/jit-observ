import {type LoaderFunctionArgs, redirect} from 'react-router';
import type {CompiledMethodsReport, CompiledMethodsStatistics, PackageOption, PaginationMeta} from "@/lib/api/types.ts";
import {ApiError} from "@/lib/api/client.ts";
import {getCompiledMethods, getMethodPackages, getMethodsStatistics} from "@/lib/api/methods.ts";
import {parsePageRequest, withPage} from '@/lib/pagination.ts';

export const METHODS_ROUTE_ID = 'methods';

export type MethodsLoaderData =
    | {
    kind: 'report';
    report: CompiledMethodsReport;
    pagination: PaginationMeta;
    statistics: CompiledMethodsStatistics;
    packages: PackageOption[];
}
    | { kind: 'unavailable' };

export async function methodsLoader({params, request}: LoaderFunctionArgs): Promise<MethodsLoaderData> {
    const {workspaceId, sessionId} = params;
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }

    const searchParams = new URL(request.url).searchParams;
    const packageFilter = searchParams.get('packageFilter') ?? undefined;
    const search = searchParams.get('search') ?? undefined;
    const {limit, offset} = parsePageRequest(searchParams);

    try {
        const page = await getCompiledMethods(
            workspaceId, sessionId, request.signal, packageFilter, search, limit, offset
        );
        const {total, totalPages} = page.pagination;
        if (offset > 0 && (total === 0 || offset >= total)) {
            const url = new URL(request.url);
            const lastPage = total === 0 ? 0 : Math.max(totalPages - 1, 0);
            throw redirect(`${url.pathname}?${withPage(url.searchParams, lastPage, limit).toString()}`);
        }
        const [statistics, packages] = await Promise.all([
            getMethodsStatistics(workspaceId, sessionId, request.signal),
            getMethodPackages(workspaceId, sessionId, request.signal),
        ]);
        return {kind: 'report', report: page.data, pagination: page.pagination, statistics, packages};
    } catch (error) {
        if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
            return {kind: 'unavailable'};
        }
        throw error;
    }
}
