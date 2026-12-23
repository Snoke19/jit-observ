import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

export type TimelinePoint = {
    readonly timestamp: number;
    readonly index: number;
    readonly event: CompilationTimelineEvent;
};

export function buildTimelinePoints(events: readonly CompilationTimelineEvent[]): TimelinePoint[] {
    return events
        .filter(hasValidTimestamp)
        .sort((a, b) => a.timestampMillis - b.timestampMillis)
        .map((event, index) => ({timestamp: event.timestampMillis, index: index + 1, event}));
}

function hasValidTimestamp(event: CompilationTimelineEvent): event is CompilationTimelineEvent & {
    timestampMillis: number;
} {
    return event.timestampMillis !== null && Number.isFinite(event.timestampMillis) && event.timestampMillis >= 0;
}