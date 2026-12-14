import {describe, expect, it} from 'vitest';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {axisMax, buildTimelinePoints, niceAxisMax} from '@/features/workbench/compilation-timeline/model/timeline.ts';

function event(
    type: CompilationTimelineEvent['type'],
    timestampSeconds: number | null,
    compileId: string | null = null,
): CompilationTimelineEvent {
    return {
        type,
        timestampSeconds,
        compileId,
        method: null,
        compiler: null,
        compilationKind: null,
        level: null,
    };
}

describe('buildTimelinePoints', () => {
    it('includes queue events', () => {
        expect(buildTimelinePoints([event('QUEUE', 1, '7')])).toEqual([{timestamp: 1, index: 1}]);
    });

    it('includes nmethod events', () => {
        expect(buildTimelinePoints([event('NMETHOD', 2, '7')])).toEqual([{timestamp: 2, index: 1}]);
    });

    it('sorts events chronologically', () => {
        expect(buildTimelinePoints([
            event('NMETHOD', 3, '9'),
            event('QUEUE', 1, '2'),
            event('NMETHOD', 2, '5'),
        ])).toEqual([
            {timestamp: 1, index: 1},
            {timestamp: 2, index: 2},
            {timestamp: 3, index: 3},
        ]);
    });

    it('keeps every event that shares a timestamp', () => {
        expect(buildTimelinePoints([
            event('NMETHOD', 1.25, '12'),
            event('QUEUE', 1.25, '13'),
            event('NMETHOD', 1.3, '14'),
        ])).toEqual([
            {timestamp: 1.25, index: 1},
            {timestamp: 1.25, index: 2},
            {timestamp: 1.3, index: 3},
        ]);
    });

    it('numbers points sequentially instead of using compile ids', () => {
        expect(buildTimelinePoints([
            event('NMETHOD', 1, '900'),
            event('QUEUE', 2, '3'),
        ])).toEqual([
            {timestamp: 1, index: 1},
            {timestamp: 2, index: 2},
        ]);
    });

    it('drops events with a missing or invalid timestamp', () => {
        expect(buildTimelinePoints([
            event('QUEUE', 0, '1'),
            event('QUEUE', null, '2'),
            event('NMETHOD', Number.NaN, '3'),
            event('NMETHOD', -1, '4'),
            event('NMETHOD', Number.POSITIVE_INFINITY, '5'),
            event('NMETHOD', Number.NEGATIVE_INFINITY, '6'),
        ])).toEqual([{timestamp: 0, index: 1}]);
    });

    it('returns an empty array for empty input', () => {
        expect(buildTimelinePoints([])).toEqual([]);
    });

    it('does not discard events that share a compile id', () => {
        expect(buildTimelinePoints([
            event('QUEUE', 1, '7'),
            event('NMETHOD', 2, '7'),
            event('NMETHOD', 3, '7'),
        ])).toEqual([
            {timestamp: 1, index: 1},
            {timestamp: 2, index: 2},
            {timestamp: 3, index: 3},
        ]);
    });

    it('satisfies the point invariants for a mixed timeline', () => {
        const events = [
            event('NMETHOD', 3, '5'),
            event('QUEUE', null, 'x'),
            event('NMETHOD', 1, '5'),
            event('QUEUE', 1, '6'),
            event('NMETHOD', Number.NaN, '7'),
            event('NMETHOD', 2, '5'),
            event('QUEUE', -1, '8'),
        ];
        const points = buildTimelinePoints(events);

        // Every valid input event produces exactly one point.
        expect(points).toHaveLength(4);

        // Timestamps are non-decreasing; indexes strictly increase from 1.
        const timestamps = points.map(point => point.timestamp);
        expect(timestamps).toEqual([...timestamps].sort((a, b) => a - b));
        expect(points.map(point => point.index)).toEqual(points.map((_, index) => index + 1));

        // The caller's array is not reordered by the sort.
        expect(events.map(e => e.timestampSeconds))
            .toEqual([3, null, 1, 1, Number.NaN, 2, -1]);
    });

    describe('niceAxisMax', () => {
        it('returns the next two-significant-figure step at or above the value', () => {
            expect(niceAxisMax(1536)).toBe(1600);
            expect(niceAxisMax(10.21)).toBe(11);
            expect(niceAxisMax(0.94)).toBe(0.94);
            expect(niceAxisMax(1500)).toBe(1500);
            expect(niceAxisMax(1499)).toBe(1500);
            expect(niceAxisMax(11)).toBe(11);
            expect(niceAxisMax(3)).toBe(3);
            expect(niceAxisMax(0.04)).toBe(0.04);
            expect(niceAxisMax(999)).toBe(1000);
        });

        it('returns 1 for non-positive or non-finite values', () => {
            expect(niceAxisMax(0)).toBe(1);
            expect(niceAxisMax(-5)).toBe(1);
            expect(niceAxisMax(Number.NaN)).toBe(1);
            expect(niceAxisMax(Number.POSITIVE_INFINITY)).toBe(1);
        });
    });

    describe('axisMax', () => {
        it('rounds the axis ceiling up to a two-significant-figure number above the last point', () => {
            expect(axisMax(1536)).toBe(1600);
            expect(axisMax(10.21)).toBe(11);
            expect(axisMax(0.94)).toBe(0.95);
            expect(axisMax(999)).toBe(1000);
        });

        it('nudges an exact rounded value up one step so the last point stays off the edge', () => {
            expect(axisMax(1500)).toBe(1600);
            expect(axisMax(10)).toBe(11);
            expect(axisMax(5)).toBe(5.1);
            expect(axisMax(1)).toBe(1.1);
            expect(axisMax(0.5)).toBe(0.51);
        });

        it('returns 1 for non-positive or non-finite values', () => {
            expect(axisMax(0)).toBe(1);
            expect(axisMax(-1)).toBe(1);
            expect(axisMax(Number.NaN)).toBe(1);
            expect(axisMax(Number.POSITIVE_INFINITY)).toBe(1);
        });
    });

});
