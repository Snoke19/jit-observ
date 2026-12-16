import {describe, expect, it} from 'vitest';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {buildTimelinePoints} from '@/features/workbench/compilation-timeline/model/timeline.ts';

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
        const queued = event('QUEUE', 1, '7');
        expect(buildTimelinePoints([queued])).toEqual([{timestamp: 1, index: 1, event: queued}]);
    });

    it('includes nmethod events', () => {
        const emitted = event('NMETHOD', 2, '7');
        expect(buildTimelinePoints([emitted])).toEqual([{timestamp: 2, index: 1, event: emitted}]);
    });

    it('retains the original event object on every point', () => {
        const events = [event('NMETHOD', 3, '9'), event('QUEUE', 1, '2')];
        const points = buildTimelinePoints(events);

        expect(points.map(point => point.event)).toEqual([events[1], events[0]]);
    });

    it('sorts events chronologically', () => {
        const events = [
            event('NMETHOD', 3, '9'),
            event('QUEUE', 1, '2'),
            event('NMETHOD', 2, '5'),
        ];
        expect(buildTimelinePoints(events)).toEqual([
            {timestamp: 1, index: 1, event: events[1]},
            {timestamp: 2, index: 2, event: events[2]},
            {timestamp: 3, index: 3, event: events[0]},
        ]);
    });

    it('keeps every event that shares a timestamp', () => {
        const events = [
            event('NMETHOD', 1.25, '12'),
            event('QUEUE', 1.25, '13'),
            event('NMETHOD', 1.3, '14'),
        ];
        expect(buildTimelinePoints(events)).toEqual([
            {timestamp: 1.25, index: 1, event: events[0]},
            {timestamp: 1.25, index: 2, event: events[1]},
            {timestamp: 1.3, index: 3, event: events[2]},
        ]);
    });

    it('numbers points sequentially instead of using compile ids', () => {
        const events = [
            event('NMETHOD', 1, '900'),
            event('QUEUE', 2, '3'),
        ];
        expect(buildTimelinePoints(events)).toEqual([
            {timestamp: 1, index: 1, event: events[0]},
            {timestamp: 2, index: 2, event: events[1]},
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
        ])).toEqual([{timestamp: 0, index: 1, event: expect.objectContaining({compileId: '1'})}]);
    });

    it('returns an empty array for empty input', () => {
        expect(buildTimelinePoints([])).toEqual([]);
    });

    it('does not discard events that share a compile id', () => {
        const events = [
            event('QUEUE', 1, '7'),
            event('NMETHOD', 2, '7'),
            event('NMETHOD', 3, '7'),
        ];
        expect(buildTimelinePoints(events)).toEqual([
            {timestamp: 1, index: 1, event: events[0]},
            {timestamp: 2, index: 2, event: events[1]},
            {timestamp: 3, index: 3, event: events[2]},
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

    it('preserves API order for events that share a timestamp', () => {
        // Stable sort: equal timestamps keep their input order positively
        // identifiable by compile id, never reordered or deduplicated.
        const points = buildTimelinePoints([
            event('QUEUE', 1, 'first'),
            event('NMETHOD', 1, 'second'),
            event('QUEUE', 1, 'third'),
            event('NMETHOD', 0.5, 'earlier'),
        ]);

        expect(points.map(point => point.timestamp)).toEqual([0.5, 1, 1, 1]);
        expect(points.map(point => point.index)).toEqual([1, 2, 3, 4]);
    });

    it('produces one point per valid event in a large mixed dataset', () => {
        const events = Array.from({length: 5000}, (_, index) =>
            event(index % 2 === 0 ? 'QUEUE' : 'NMETHOD', index, String(index % 7)));
        const points = buildTimelinePoints(events);

        expect(points).toHaveLength(5000);
        expect(points.at(-1)).toEqual({timestamp: 4999, index: 5000, event: events[4999]});
        expect(points.map(point => point.index)).toEqual(
            Array.from({length: 5000}, (_, index) => index + 1),
        );
    });

});
