import {apiFetch} from './client';
import {
    type CompiledMethodInfo,
    CompiledMethodInfoSchema,
    type CompiledMethodsStatistics,
    CompiledMethodsStatisticsSchema,
    type MethodBytecodeMetrics,
    MethodBytecodeMetricsSchema,
    type MethodPackageCounts,
    MethodPackageCountsSchema,
    type PackageOption,
    type PagedCompiledMethodsReport,
    PagedCompiledMethodsReportSchema,
    type PagedMethodOptions,
    PagedMethodOptionsSchema
} from './types';

export const COMPILED_METHOD_SORT_KEYS = [
    'compileId',
    'method',
    'compiler',
    'level',
    'iicount',
    'compiles',
    'nativeSize',
    'queued',
    'compileStart',
    'nmethodEmit',
] as const;
export type CompiledMethodSortKey = typeof COMPILED_METHOD_SORT_KEYS[number];
export type SortDirection = 'asc' | 'desc';

export function getCompiledMethods(workspaceId: string,
                                   sessionId: string,
                                   signal?: AbortSignal,
                                   packageFilter?: string,
                                   search?: string,
                                   limit?: number,
                                   offset?: number,
                                   sort?: CompiledMethodSortKey,
                                   direction?: SortDirection): Promise<PagedCompiledMethodsReport> {
    const params = new URLSearchParams();
    if (packageFilter) {
        params.set('packageFilter', packageFilter);
    }
    if (search) {
        params.set('search', search);
    }
    if (limit !== undefined) {
        params.set('limit', String(limit));
    }
    if (offset !== undefined) {
        params.set('offset', String(offset));
    }
    if (sort !== undefined) {
        params.set('sort', sort);
    }
    if (direction !== undefined) {
        params.set('direction', direction);
    }

    const queryString = params.toString();
    const query = queryString ? `?${queryString}` : '';
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods${query}`,
        PagedCompiledMethodsReportSchema,
        {signal},
    );
}

export function getCompiledMethod(workspaceId: string,
                                  sessionId: string,
                                  methodId: string,
                                  signal?: AbortSignal): Promise<CompiledMethodInfo> {
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/${encodeURIComponent(methodId)}`,
        CompiledMethodInfoSchema,
        {signal},
    );
}

export function getMethodBytecodeMetrics(workspaceId: string,
                                         sessionId: string,
                                         methodId: string,
                                         signal?: AbortSignal): Promise<MethodBytecodeMetrics> {
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/${encodeURIComponent(methodId)}/bytecode-stat`,
        MethodBytecodeMetricsSchema,
        {signal},
    );
}

export function getMethodsStatistics(workspaceId: string,
                                     sessionId: string,
                                     signal?: AbortSignal): Promise<CompiledMethodsStatistics> {
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/statistics`,
        CompiledMethodsStatisticsSchema,
        {signal},
    );
}

export function getMethodOptions(workspaceId: string,
                                 sessionId: string,
                                 signal?: AbortSignal,
                                 search?: string,
                                 limit?: number,
                                 offset?: number): Promise<PagedMethodOptions> {
    const params = new URLSearchParams();
    const trimmedSearch = search?.trim();
    if (trimmedSearch) {
        params.set('search', trimmedSearch);
    }
    if (limit !== undefined) {
        params.set('limit', String(limit));
    }
    if (offset !== undefined) {
        params.set('offset', String(offset));
    }

    const queryString = params.toString();
    const query = queryString ? `?${queryString}` : '';
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/options${query}`,
        PagedMethodOptionsSchema,
        {signal},
    );
}

export async function getMethodPackages(workspaceId: string, sessionId: string, signal?: AbortSignal): Promise<PackageOption[]> {
    const counts: MethodPackageCounts = await apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods-packages`,
        MethodPackageCountsSchema,
        {signal},
    );

    return Object.entries(counts)
        .map(([name, count]) => ({name, count}))
        .sort((a, b) => a.name.localeCompare(b.name));
}
