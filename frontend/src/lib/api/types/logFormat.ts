export const LogFormat = {
    hotspot: 'hotspot',
    j9: 'j9',
    graal: 'graal',
} as const;

export type LogFormat = (typeof LogFormat)[keyof typeof LogFormat];

export const LOG_FORMAT_LABELS: Record<LogFormat, string> = {
    [LogFormat.hotspot]: 'HotSpot LogCompilation',
    [LogFormat.j9]: 'OpenJ9',
    [LogFormat.graal]: 'Graal VM',
};

/** Mirrors the server, which matches the logFormat upload field case-insensitively. */
export function parseLogFormat(value: string): LogFormat | null {
    const key = value.toLowerCase();
    return Object.values(LogFormat).find((format) => format === key) ?? null;
}
