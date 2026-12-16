export const CompilationTimelineEventType = {
    QUEUE: 'QUEUE',
    NMETHOD: 'NMETHOD',
} as const;

export type CompilationTimelineEventType =
    (typeof CompilationTimelineEventType)[keyof typeof CompilationTimelineEventType];

export const COMPILATION_TIMELINE_EVENT_TYPE_LABELS: Record<CompilationTimelineEventType, string> = {
    [CompilationTimelineEventType.QUEUE]: 'Queued',
    [CompilationTimelineEventType.NMETHOD]: 'NMethod emitted',
};
