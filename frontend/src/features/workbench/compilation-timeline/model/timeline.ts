import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

export type TimelinePoint = {
    readonly timestamp: number;
    readonly index: number;
    readonly event: CompilationTimelineEvent;
};

export function buildTimelinePoints(events: readonly CompilationTimelineEvent[]): TimelinePoint[] {
    return events
        .filter(hasValidTimestamp)
        .sort((a, b) => a.timestampSeconds - b.timestampSeconds)
        .map((event, index) => ({timestamp: event.timestampSeconds, index: index + 1, event}));
}

function hasValidTimestamp(event: CompilationTimelineEvent): event is CompilationTimelineEvent & {
    timestampSeconds: number;
} {
    return event.timestampSeconds !== null
        && Number.isFinite(event.timestampSeconds)
        && event.timestampSeconds >= 0;
}