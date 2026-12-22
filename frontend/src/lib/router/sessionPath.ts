export function sessionPath(workspaceId: string, sessionId?: string): string {
    const base = `/workspaces/${encodeURIComponent(workspaceId)}/sessions`;
    return sessionId === undefined ? base : `${base}/${encodeURIComponent(sessionId)}`;
}
