/** URL of a workspace's session list, or of one session inside it. */
export function sessionPath(workspaceId: string, sessionId?: string): string {
    const base = `/workspaces/${encodeURIComponent(workspaceId)}/sessions`;
    return sessionId === undefined ? base : `${base}/${encodeURIComponent(sessionId)}`;
}
