import {describe, expect, it} from 'vitest';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {CompilationTimelineEventType} from '@/lib/api/types/compilationTimelineEventType.ts';
import {
    buildTimelinePoints,
    countTimestampTies,
    createElapsedTickFormatter,
    elapsedAxisUnit,
    hasAnyValidTimestamp,
    markerKind,
    pointsForMethod,
    summarizeTimeline,
} from '@/features/workbench/compilation-timeline/model/timeline.ts';

const methodRef = (methodId: string) => ({methodId, name: methodId});

function event(
    timestampSeconds: number,
    type: CompilationTimelineEvent['type'],
    overrides: Partial<CompilationTimelineEvent> = {},
): CompilationTimelineEvent {
    return {
        type,
        timestampSeconds,
        compileId: null,
        method: null,
        compiler: null,
        compilationKind: null,
        level: null,
        ...overrides,
    };
}

describe('buildTimelinePoints', () => {
    // The API contract guarantees chronological order (see openapi.yaml), so
    // the builder only filters unusable timestamps and assigns counts; the
    // fixtures below are already in server order.
    it('increments the cumulative count once per event, in arrival order', () => {
        const nmethodAt1 = event(1, CompilationTimelineEventType.NMETHOD);
        const queueAt2 = event(2, CompilationTimelineEventType.QUEUE);
        const queueAt3 = event(3, CompilationTimelineEventType.QUEUE);
        const points = buildTimelinePoints([nmethodAt1, queueAt2, queueAt3]);

        expect(points.map(point => point.timestamp)).toEqual([1, 2, 3]);
        expect(points.map(point => point.count)).toEqual([1, 2, 3]);
        expect(points.map(point => point.event)).toEqual([nmethodAt1, queueAt2, queueAt3]);
    });

    it('keeps arrival order for equal timestamps', () => {
        const nmethod = event(1.5, CompilationTimelineEventType.NMETHOD);
        const queue = event(1.5, CompilationTimelineEventType.QUEUE);
        const points = buildTimelinePoints([nmethod, queue]);

        expect(points.map(point => point.event)).toEqual([nmethod, queue]);
        expect(points.map(point => point.count)).toEqual([1, 2]);
    });

    it('indexes every point so callers never need a linear search', () => {
        const points = buildTimelinePoints([
            event(1, CompilationTimelineEventType.QUEUE),
            event(2, CompilationTimelineEventType.QUEUE),
            event(3, CompilationTimelineEventType.NMETHOD),
        ]);

        expect(points.map(point => point.index)).toEqual([0, 1, 2]);
        expect(points.every((point, index) => point.count === index + 1)).toBe(true);
    });

    it('preserves sub-second timestamps inside one second', () => {
        const early = event(1.1, CompilationTimelineEventType.QUEUE);
        const mid = event(1.5, CompilationTimelineEventType.NMETHOD);
        const late = event(1.9, CompilationTimelineEventType.NMETHOD);
        const points = buildTimelinePoints([early, mid, late]);

        expect(points.map(point => point.event)).toEqual([early, mid, late]);
        expect(points.map(point => point.timestamp)).toEqual([1.1, 1.5, 1.9]);
    });

    it('builds a cumulative series for a large event collection', () => {
        const events = Array.from({length: 20_000}, (_, index) => event(index, index % 2 ? CompilationTimelineEventType.NMETHOD : CompilationTimelineEventType.QUEUE));
        const points = buildTimelinePoints(events);

        expect(points).toHaveLength(20_000);
        expect(points[0].count).toBe(1);
        expect(points[19_999].count).toBe(20_000);
        expect(points[19_999].timestamp).toBe(19_999);
    });

    it('leaves events without a usable timestamp out of the plotted series', () => {
        const early = event(0.5, CompilationTimelineEventType.QUEUE);
        const late = event(2, CompilationTimelineEventType.NMETHOD);
        const points = buildTimelinePoints([
            early,
            event(0, CompilationTimelineEventType.NMETHOD, {timestampSeconds: null}),
            event(0, CompilationTimelineEventType.NMETHOD, {timestampSeconds: -1}),
            late,
        ]);

        expect(points.map(point => point.event)).toEqual([early, late]);
        expect(points.map(point => point.count)).toEqual([1, 2]);
    });
});

describe('hasAnyValidTimestamp', () => {
    it('returns false for an empty event list', () => {
        expect(hasAnyValidTimestamp([])).toBe(false);
    });

    it('returns false when every timestamp is unusable', () => {
        expect(hasAnyValidTimestamp([
            event(0, CompilationTimelineEventType.QUEUE, {timestampSeconds: null}),
            event(Number.NaN, CompilationTimelineEventType.NMETHOD),
            event(-1, CompilationTimelineEventType.NMETHOD),
        ])).toBe(false);
    });

    it('treats a zero timestamp as valid', () => {
        expect(hasAnyValidTimestamp([event(0, CompilationTimelineEventType.QUEUE)])).toBe(true);
    });

    it('finds a usable timestamp among unusable ones', () => {
        expect(hasAnyValidTimestamp([
            event(0, CompilationTimelineEventType.QUEUE, {timestampSeconds: null}),
            event(1.5, CompilationTimelineEventType.NMETHOD),
        ])).toBe(true);
    });

    it('returns false for infinite timestamps', () => {
        expect(hasAnyValidTimestamp([
            event(Number.POSITIVE_INFINITY, CompilationTimelineEventType.QUEUE),
            event(Number.NEGATIVE_INFINITY, CompilationTimelineEventType.NMETHOD),
        ])).toBe(false);
    });
});

describe('countTimestampTies', () => {
    it('counts how many points share each timestamp in one pass', () => {
        const points = buildTimelinePoints([
            event(1.5, CompilationTimelineEventType.QUEUE),
            event(1.5, CompilationTimelineEventType.NMETHOD),
            event(2, CompilationTimelineEventType.QUEUE),
            event(1.5, CompilationTimelineEventType.QUEUE),
        ]);

        const ties = countTimestampTies(points);

        expect(ties.get(1.5)).toBe(3);
        expect(ties.get(2)).toBe(1);
        expect(ties.get(9)).toBeUndefined();
    });
});

describe('pointsForMethod', () => {
    const runQueue = event(1, CompilationTimelineEventType.QUEUE, {method: methodRef('method-1')});
    const otherNmethod = event(1.5, CompilationTimelineEventType.NMETHOD, {method: methodRef('method-2')});
    const runNmethod = event(2, CompilationTimelineEventType.NMETHOD, {method: methodRef('method-1')});
    const unresolved = event(3, CompilationTimelineEventType.NMETHOD);
    const points = buildTimelinePoints([runQueue, otherNmethod, runNmethod, unresolved]);

    it('returns only the selected method points, in plotted order', () => {
        expect(pointsForMethod(points, 'method-1').map(point => point.event))
            .toEqual([runQueue, runNmethod]);
        expect(pointsForMethod(points, 'method-2').map(point => point.event))
            .toEqual([otherNmethod]);
    });

    it('never matches unresolved events or an unknown method', () => {
        expect(pointsForMethod(points, null)).toEqual([]);
        expect(pointsForMethod(points, 'method-99')).toEqual([]);
        // Each point keeps its global cumulative count, so markers land on
        // the global line rather than a per-method count.
        expect(pointsForMethod(points, 'method-1').map(point => point.count)).toEqual([1, 3]);
    });
});

describe('markerKind', () => {
    it('classifies queued events and compilers without inferring one', () => {
        expect(markerKind(event(0, CompilationTimelineEventType.QUEUE, {compiler: 'C2'}))).toBe('queue');
        expect(markerKind(event(0, CompilationTimelineEventType.NMETHOD, {compiler: 'C1'}))).toBe('c1');
        expect(markerKind(event(0, CompilationTimelineEventType.NMETHOD, {compiler: 'C2'}))).toBe('c2');
        expect(markerKind(event(0, CompilationTimelineEventType.NMETHOD))).toBe('other');
    });
});

describe('summarizeTimeline', () => {
    it('counts each event, keeps queue and nmethod separate, and counts OSR nmethods', () => {
        const summary = summarizeTimeline([
            event(0, CompilationTimelineEventType.QUEUE, {compiler: 'C1'}),
            event(1, CompilationTimelineEventType.NMETHOD, {compiler: 'C1', compilationKind: 'OSR'}),
            event(2, CompilationTimelineEventType.NMETHOD, {compiler: 'C2'}),
            event(3, CompilationTimelineEventType.NMETHOD),
        ]);

        expect(summary).toEqual({total: 4, queue: 1, nmethod: 3, c1: 1, c2: 1, osr: 1});
    });

    it('does not count a compiler carried only by a queue event', () => {
        const summary = summarizeTimeline([event(0, CompilationTimelineEventType.QUEUE, {compiler: 'C2'})]);

        expect(summary.c1).toBe(0);
        expect(summary.c2).toBe(0);
    });
});

describe('elapsedAxisUnit', () => {
    it('names the unit the tick formatter prints', () => {
        expect(elapsedAxisUnit(0.05)).toBe('seconds');
        expect(elapsedAxisUnit(45)).toBe('seconds');
        expect(elapsedAxisUnit(90)).toBe('min:sec');
        expect(elapsedAxisUnit(3_700)).toBe('hr:min:sec');
    });
});

describe('createElapsedTickFormatter', () => {
    it('adds sub-second precision while zoomed in', () => {
        expect(createElapsedTickFormatter(0.05)(0.125)).toBe('0.125 s');
        expect(createElapsedTickFormatter(5)(2.5)).toBe('2.5 s');
    });

    it('switches to whole-minute and hour clocks for long sessions', () => {
        expect(createElapsedTickFormatter(30)(30)).toBe('30 s');
        expect(createElapsedTickFormatter(90)(90)).toBe('1:30');
        expect(createElapsedTickFormatter(3_700)(3_700)).toBe('1:01:40');
    });
});
