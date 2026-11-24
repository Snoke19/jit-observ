import {apiFetch, NoContentSchema} from './client';
import {
    type Session,
    type SessionListResponse,
    SessionListResponseSchema,
    type SessionParseInfo,
    SessionParseInfoSchema,
    SessionSchema,
    type SessionUploadConfig,
} from './types';

function sessionsPath(workspaceId: string): string {
    return `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions`;
}

function sessionPath(workspaceId: string, sessionId: string): string {
    return `${sessionsPath(workspaceId)}/${encodeURIComponent(sessionId)}`;
}

export function listSessions(workspaceId: string, signal?: AbortSignal): Promise<SessionListResponse> {
    return apiFetch(sessionsPath(workspaceId), SessionListResponseSchema, {signal});
}

/** Uploads a JIT log and parses it synchronously. The server validates the multipart fields. */
export function createAndUploadSession(workspaceId: string,
                                       name: string,
                                       log: File | Blob,
                                       config: SessionUploadConfig,
                                       filename?: string): Promise<Session> {
    const form = new FormData();
    form.append('name', name);
    form.append('log', log, filename ?? (log instanceof File ? log.name : 'log'));
    appendUploadConfig(form, config);

    return apiFetch(sessionsPath(workspaceId), SessionSchema, {
        method: 'POST',
        body: form,
    });
}

function appendUploadConfig(form: FormData, config: SessionUploadConfig): void {
    for (const key of ['logFormat', 'projectDirectory', 'jdkHome'] as const) {
        const value = config[key].trim();
        if (value) form.append(key, value);
    }
}

/** Deletes the session and its persisted report files. Expects HTTP 204. */
export function deleteSessionRequest(workspaceId: string, sessionId: string): Promise<void> {
    return apiFetch(sessionPath(workspaceId, sessionId), NoContentSchema, {
        method: 'DELETE',
    });
}

/** Reads the persisted parser report and its session metadata. */
export function getParserInfo(workspaceId: string, sessionId: string, signal?: AbortSignal): Promise<SessionParseInfo> {
    return apiFetch(
        `${sessionPath(workspaceId, sessionId)}/parser-info`,
        SessionParseInfoSchema,
        {signal},
    );
}
