import {apiFetch, isSession, isSessionParseInfo, isSessionSummaryArray} from './client';
import type {Session, SessionParseInfo, SessionSummary, SessionUploadConfig} from './types';

/**
 * Session summaries of a workspace, ascending by createdAt. Unknown but
 * well-formed workspace ids answer 200 with an empty list, never 404.
 */
export function listSessions(workspaceId: string, signal?: AbortSignal,): Promise<SessionSummary[]> {
    return apiFetch<SessionSummary[]>(
        `/api/workspaces/${workspaceId}/sessions`,
        {signal, validate: isSessionSummaryArray},
    );
}

/**
 * Create a session and upload its JIT log in one synchronous multipart
 * request (required `name` text part + `log` file part); parsing completes
 * inside the request, so the returned session is DONE with done=true.
 * Optional parsing configuration rides along as extra form fields (see
 * SessionUploadConfig): blank strings and empty arrays are dropped so the
 * server sees "use the defaults", list entries are sent trimmed as repeated
 * fields, and includeJdkSources is sent as 'true'/'false' only when defined.
 * 400 INVALID_REQUEST for a missing/blank name, malformed multipart body, an
 * over-long/control-character filename, a non-boolean includeJdkSources, or
 * an unknown logFormat key; 404 WORKSPACE_NOT_FOUND; 413 PAYLOAD_TOO_LARGE;
 * 422 INVALID_LOG marks the session FAILED (retrying means creating a new
 * session) — also the outcome of invalid config paths or a known but
 * unregistered logFormat; an invalid jdkHome only warns; 500 STORAGE_ERROR.
 */
export function createAndUploadSession(workspaceId: string, name: string, log: File | Blob, config?: SessionUploadConfig, filename?: string,): Promise<Session> {
    const form = new FormData();
    form.append('name', name);
    form.append('log', log, filename ?? (log instanceof File ? log.name : 'log'));
    appendUploadConfig(form, config);

    return apiFetch<Session>(
        `/api/workspaces/${workspaceId}/sessions`,
        {method: 'POST', body: form, validate: isSession},
    );
}

/** Appends the config fields per the multipart contract; blank/empty means omitted. */
function appendUploadConfig(form: FormData, config: SessionUploadConfig = {}): void {
    const scalars: Array<[string, string | undefined]> = [
        ['logFormat', config.logFormat],
        ['projectDirectory', config.projectDirectory],
        ['artifactsDirectory', config.artifactsDirectory],
        ['jdkHome', config.jdkHome],
    ];

    for (const [field, value] of scalars) {
        const trimmed = value?.trim();
        if (trimmed) {
            form.append(field, trimmed);
        }
    }

    const lists: Array<[string, string[] | undefined]> = [
        ['classLocations', config.classLocations],
        ['sourceLocations', config.sourceLocations],
    ];

    for (const [field, entries] of lists) {
        for (const entry of entries ?? []) {
            const trimmed = entry.trim();
            if (trimmed) {
                form.append(field, trimmed);
            }
        }
    }

    if (config.includeJdkSources !== undefined) {
        form.append('includeJdkSources', String(config.includeJdkSources));
    }
}

/** Deletes the session and its persisted report files. 204 on success. */
export function deleteSession(workspaceId: string, sessionId: string,): Promise<void> {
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
