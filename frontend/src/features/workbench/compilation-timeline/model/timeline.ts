import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

/** One JIT event: X is its timestamp, Y its one-based chronological position. */
export type TimelinePoint = {
    readonly timestamp: number;
    readonly index: number;
};

/**
 * Every valid timeline event as a (timestamp, event index) point, sorted by
 * time. QUEUE and NMETHOD events both count. The sort is stable, so events
 * with an equal timestamp keep their API order.
 */
export function buildTimelinePoints(events: readonly CompilationTimelineEvent[]): TimelinePoint[] {
    return events
        .filter(hasValidTimestamp)
        .sort((a, b) => a.timestampSeconds - b.timestampSeconds)
        .map((event, index) => ({timestamp: event.timestampSeconds, index: index + 1}));
}

function hasValidTimestamp(event: CompilationTimelineEvent): event is CompilationTimelineEvent & {
    timestampSeconds: number
} {
    const timestamp = event.timestampSeconds;
    return timestamp !== null && Number.isFinite(timestamp) && timestamp >= 0;
}