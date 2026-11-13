import {apiFetch, isCompiledMethodsReport} from './client';
import type {CompiledMethodsReport} from './types';

/**
 * Compiled-methods analysis of a persisted session report: aggregate
 * compilation statistics plus every method with at least one compilation
 * record. 404 SESSION_NOT_FOUND when the session is absent or belongs to
 * another workspace; 404 REPORT_READ_FAILED when the session is not DONE or
 * has no report file; 422 REPORT_READ_FAILED when the report cannot be read.
 */
export function getCompiledMethods(workspaceId: string, sessionId: string, signal?: AbortSignal,): Promise<CompiledMethodsReport> {
    return apiFetch<CompiledMethodsReport>(
        `/api/workspaces/${workspaceId}/sessions/${sessionId}/methods`,
        {signal, validate: isCompiledMethodsReport},
    );
}
