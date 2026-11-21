import {apiFetch} from './client';
import {
    type CompiledMethodsReport,
    CompiledMethodsReportSchema,
    type MethodPackageCounts,
    MethodPackageCountsSchema,
    type PackageOption
} from './types';

export function getCompiledMethods(workspaceId: string,
                                   sessionId: string,
                                   signal?: AbortSignal,
                                   packageFilter?: string): Promise<CompiledMethodsReport> {
    const query = packageFilter ? `?packageFilter=${encodeURIComponent(packageFilter)}` : '';
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods${query}`,
        CompiledMethodsReportSchema,
        {signal},
    );
}

export async function getMethodPackages(workspaceId: string, sessionId: string, signal?: AbortSignal): Promise<PackageOption[]> {
    const counts: MethodPackageCounts = await apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/packages`,
        MethodPackageCountsSchema,
        {signal},
    );

    return Object.entries(counts)
        .map(([name, count]) => ({name, count}))
        .sort((a, b) => a.name.localeCompare(b.name));
}
