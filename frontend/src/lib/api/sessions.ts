import {apiFetch, isSession, isSessionListResponse, isSessionParseInfo} from './client';
import type {Session, SessionListResponse, SessionParseInfo, SessionUploadConfig} from './types';

export function listSessions(workspaceId: string, signal?: AbortSignal,): Promise<SessionListResponse> {
    return apiFetch<SessionListResponse>(`/api/workspaces/${workspaceId}/sessions`, {
        signal,
        validate: isSessionListResponse,
    });
}

/**
 * Create a session and upload its JIT log in one synchronous multipart
 * request (required `name` text part + `log` file part + required parsing
 * configuration fields: `logFormat`, `projectDirectory`, `jdkHome`).
 * Parsing completes inside the request, so the returned session is DONE with done=true.
 * 400 INVALID_REQUEST for a missing/blank name, missing log part, malformed multipart body,
 * over-long/control-character filename, or missing/blank/unknown parsing configuration field;
 * 404 WORKSPACE_NOT_FOUND; 413 PAYLOAD_TOO_LARGE; 422 INVALID_LOG for unparseable logs,
 * an unreadable projectDirectory, or known-but-unregistered logFormat; an invalid jdkHome
 * records a warning; 500 STORAGE_ERROR.
 */
export function createAndUploadSession(workspaceId: string,
                                       name: string,
                                       log: File | Blob,
                                       config?: Partial<SessionUploadConfig>,
                                       filename?: string): Promise<Session> {
    const form = new FormData();
    form.append('name', name);
    form.append('log', log, filename ?? (log instanceof File ? log.name : 'log'));
    appendUploadConfig(form, config);

    return apiFetch<Session>(
        `/api/workspaces/${workspaceId}/sessions`,
        {method: 'POST', body: form, validate: isSession},
    );
}

/** Appends the required parsing configuration fields (logFormat, projectDirectory, jdkHome). */
function appendUploadConfig(form: FormData, config?: Partial<SessionUploadConfig>): void {
    if (!config) return;
    if (config.logFormat?.trim()) {
        form.append('logFormat', config.logFormat.trim());
    }
    if (config.projectDirectory?.trim()) {
        form.append('projectDirectory', config.projectDirectory.trim());
    }
    if (config.jdkHome?.trim()) {
        form.append('jdkHome', config.jdkHome.trim());
    }
}

/** Deletes the session and its persisted report files. 204 on success. */
export function deleteSessionRequest(workspaceId: string, sessionId: string,): Promise<void> {
    return apiFetch<void>(
        `/api/workspaces/${workspaceId}/sessions/${sessionId}`,
        {method: 'DELETE'},
    );
}

/**
 * Persisted ParserInfo report wrapped with session metadata (id, name,
 * state, status). 404 SESSION_NOT_FOUND when the session is absent or
 * belongs to another workspace; 404 REPORT_READ_FAILED when it is not DONE
 * or has no report file; 422 REPORT_READ_FAILED when the report exists but
 * cannot be read/deserialized.
 */
export function getParserInfo(workspaceId: string, sessionId: string, signal?: AbortSignal,): Promise<SessionParseInfo> {
    return apiFetch<SessionParseInfo>(
        `/api/workspaces/${workspaceId}/sessions/${sessionId}/parser-info`,
        {signal, validate: isSessionParseInfo},
    );
}
