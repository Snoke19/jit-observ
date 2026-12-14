import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

/** One JIT event: X is its timestamp, Y is its one-based chronological position. */
export type TimelinePoint = {
    readonly timestamp: number;
    readonly index: number;
};

/**
 * Build timeline points from raw events.
 *
 * - Events without a finite, non-negative timestamp are dropped.
 * - Points are ordered by timestamp ascending.
 * - Events that share a timestamp keep their original API order (sort is stable).
 * - `index` is one-based and reflects the chronological position after sorting.
 */
export function buildTimelinePoints(events: readonly CompilationTimelineEvent[]): TimelinePoint[] {
    return events
        .filter(hasValidTimestamp)
        .sort((a, b) => a.timestampSeconds - b.timestampSeconds)
        .map((event, index) => ({timestamp: event.timestampSeconds, index: index + 1}));
}

function hasValidTimestamp(event: CompilationTimelineEvent): event is CompilationTimelineEvent & {
    timestampSeconds: number;
} {
    return event.timestampSeconds !== null
        && Number.isFinite(event.timestampSeconds)
        && event.timestampSeconds >= 0;
}