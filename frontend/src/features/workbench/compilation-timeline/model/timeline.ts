import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {Compiler} from '@/lib/api/types/compiler.ts';
import {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import {CompilationTimelineEventType} from '@/lib/api/types/compilationTimelineEventType.ts';

export type TimelinePoint = {
    readonly event: CompilationTimelineEvent;
    readonly timestamp: number;
    readonly count: number;
    /** Position in the plotted series; lets callers avoid linear searches. */
    readonly index: number;
};

export type MarkerKind = 'queue' | 'c1' | 'c2' | 'other';

export type TimelineSummary = {
    readonly total: number;
    readonly queue: number;
    readonly nmethod: number;
    readonly c1: number;
    readonly c2: number;
    readonly osr: number;
};

const SECONDS_PER_MINUTE = 60;
const SECONDS_PER_HOUR = 3_600;
const MAX_TICK_DECIMALS = 6;
const SUB_SECOND_TICK_DECIMALS = 2;
const SUB_MINUTE_TICK_DECIMALS = 1;

/**
 * Cumulative series in the order the events arrive: every timestamped
 * QUEUE/NMETHOD event adds exactly one step. The API contract guarantees
 * chronological order (equal timestamps keep backend emission order), so no
 * re-sorting happens here; events without a usable timestamp are not plotted
 * and do not advance the count.
 */
export function buildTimelinePoints(events: readonly CompilationTimelineEvent[]): TimelinePoint[] {
    const points: TimelinePoint[] = [];

    for (const event of events) {
        const timestamp = plotTimestamp(event);
        if (timestamp === null) continue;

        const index = points.length;
        points.push({event, timestamp, count: index + 1, index});
    }

    return points;
}

/** Whether any event carries a usable timestamp, without building points. */
export function hasAnyValidTimestamp(events: readonly CompilationTimelineEvent[]): boolean {
    return events.some(event => plotTimestamp(event) !== null);
}

function plotTimestamp(event: CompilationTimelineEvent): number | null {
    const value = event.timestampSeconds;
    return value !== null && Number.isFinite(value) && value >= 0 ? value : null;
}

/**
 * How many plotted points share each timestamp, keyed by timestamp.
 * Built once per dataset so the hover tooltip never rescans the whole series.
 */
export function countTimestampTies(points: readonly TimelinePoint[]): Map<number, number> {
    const ties = new Map<number, number>();
    for (const point of points) {
        ties.set(point.timestamp, (ties.get(point.timestamp) ?? 0) + 1);
    }
    return ties;
}

/**
 * Points belonging to one method (matched by report method id), in plotted
 * order. Events without a resolved method never match.
 */
export function pointsForMethod(points: readonly TimelinePoint[], methodId: string | null): TimelinePoint[] {
    if (methodId === null) return [];
    return points.filter(point => point.event.method?.methodId === methodId);
}

/** Marker family; compiler identity is read from the event, never inferred. */
export function markerKind(event: CompilationTimelineEvent): MarkerKind {
    if (event.type === CompilationTimelineEventType.QUEUE) return 'queue';
    if (event.compiler === Compiler.C1) return 'c1';
    if (event.compiler === Compiler.C2) return 'c2';
    return 'other';
}

/** Counts read straight from the events — a QUEUE and its NMETHOD count twice. */
export function summarizeTimeline(events: readonly CompilationTimelineEvent[]): TimelineSummary {
    let queue = 0;
    let nmethod = 0;
    let c1 = 0;
    let c2 = 0;
    let osr = 0;

    for (const event of events) {
        if (event.type === CompilationTimelineEventType.QUEUE) {
            queue++;
            continue;
        }

        if (event.type !== CompilationTimelineEventType.NMETHOD) continue;

        nmethod++;

        if (event.compiler === Compiler.C1) c1++;
        if (event.compiler === Compiler.C2) c2++;
        if (event.compilationKind === CompilationKind.OSR) osr++;
    }

    return {
        total: queue + nmethod,
        queue,
        nmethod,
        c1,
        c2,
        osr,
    };
}

/**
 * Axis labels for the visible span: sub-second precision while zoomed in,
 * m:ss/h:mm:ss once whole minutes fit.
 */
export function createElapsedTickFormatter(spanSeconds: number): (seconds: number) => string {
    const span = normalizedSpan(spanSeconds);

    if (span < SECONDS_PER_MINUTE) {
        const decimals = tickDecimals(span);
        return seconds => `${trimFraction(seconds.toFixed(decimals))} s`;
    }

    if (span < SECONDS_PER_HOUR) {
        return formatMinutes;
    }

    return formatHours;
}

/** Name of the unit the tick formatter uses for this span. */
export function elapsedAxisUnit(spanSeconds: number): string {
    const span = normalizedSpan(spanSeconds);
    if (span < SECONDS_PER_MINUTE) return 'seconds';
    return span < SECONDS_PER_HOUR ? 'min:sec' : 'hr:min:sec';
}

function formatMinutes(seconds: number): string {
    const minutes = Math.floor(seconds / SECONDS_PER_MINUTE);
    const remaining = Math.floor(seconds % SECONDS_PER_MINUTE);
    return `${minutes}:${pad2(remaining)}`;
}

function formatHours(seconds: number): string {
    const hours = Math.floor(seconds / SECONDS_PER_HOUR);
    const minutes = Math.floor((seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE);
    const remaining = Math.floor(seconds % SECONDS_PER_MINUTE);
    return `${hours}:${pad2(minutes)}:${pad2(remaining)}`;
}

function tickDecimals(span: number): number {
    if (span < 1) {
        return Math.min(MAX_TICK_DECIMALS, Math.max(1, Math.ceil(-Math.log10(span)) + 1));
    }
    return span < 10 ? SUB_SECOND_TICK_DECIMALS : SUB_MINUTE_TICK_DECIMALS;
}

function normalizedSpan(spanSeconds: number): number {
    return Number.isFinite(spanSeconds) && spanSeconds > 0 ? spanSeconds : 1;
}

function trimFraction(value: string): string {
    return value.includes('.') ? value.replace(/\.?0+$/, '') : value;
}

function pad2(value: number): string {
    return String(value).padStart(2, '0');
}