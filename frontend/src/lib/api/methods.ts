import {apiFetch} from './client';
import {
    type CompiledMethodInfo,
    CompiledMethodInfoSchema,
    type CompiledMethodsStatistics,
    CompiledMethodsStatisticsSchema,
    type MethodOption,
    MethodOptionArraySchema,
    type MethodPackageCounts,
    MethodPackageCountsSchema,
    type PackageOption,
    type PagedCompiledMethodsReport,
    PagedCompiledMethodsReportSchema
} from './types';

export function getCompiledMethods(workspaceId: string,
                                   sessionId: string,
                                   signal?: AbortSignal,
                                   packageFilter?: string,
                                   search?: string,
                                   limit?: number,
                                   offset?: number): Promise<PagedCompiledMethodsReport> {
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

export function getMethodsStatistics(workspaceId: string,
                                     sessionId: string,
                                     signal?: AbortSignal): Promise<CompiledMethodsStatistics> {
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/statistics`,
        CompiledMethodsStatisticsSchema,
        {signal},
    );
}

export function getMethodOptions(workspaceId: string, sessionId: string, signal?: AbortSignal): Promise<MethodOption[]> {
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/options`,
        MethodOptionArraySchema,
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
