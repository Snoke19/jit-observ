import {apiFetch} from './client';
import {type CompiledMethodsReport, CompiledMethodsReportSchema} from './types';

export function getCompiledMethods(workspaceId: string, sessionId: string, signal?: AbortSignal): Promise<CompiledMethodsReport> {
    return apiFetch(
        `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods`,
        CompiledMethodsReportSchema,
        {signal},
    );
}
