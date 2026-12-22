import {describe, expect, it} from 'vitest';
import {
    TIMELINE_FAILED_BAR_COLOR,
    TIMELINE_FAILED_MARKER_COLOR,
    TIMELINE_INSTALLED_MARKER_COLOR,
    TIMELINE_QUEUE_COLOR,
    timelineEventPointColor,
} from '@/lib/colors/timeline-colors.ts';

describe('timeline colors', () => {
    it('uses the Method Details queue-wait color for QUEUE events', () => {
        expect(timelineEventPointColor({
            type: 'QUEUE',
            compiler: 'C1',
            compilationKind: null
        })).toBe(TIMELINE_QUEUE_COLOR);
        expect(TIMELINE_QUEUE_COLOR).toEqual({className: 'bg-warning/45', token: '--warning', alpha: 0.45});
    });

    it('uses the Method Details execution classification color for NMETHOD events', () => {
        expect(timelineEventPointColor({type: 'NMETHOD', compiler: 'C1', compilationKind: null})).toEqual({
            className: 'bg-compiler-c1',
            token: '--compiler-c1',
            outline: undefined,
        });
        expect(timelineEventPointColor({type: 'NMETHOD', compiler: 'C2', compilationKind: null})).toEqual({
            className: 'bg-compiler-c2',
            token: '--compiler-c2',
            outline: undefined,
        });
        expect(timelineEventPointColor({type: 'NMETHOD', compiler: null, compilationKind: 'UNKNOWN'})).toEqual({
            className: 'border border-muted-foreground',
            token: '--muted-foreground',
            outline: true,
        });
    });

    it('keeps the Method Details failure and outcome colors in the shared table', () => {
        expect(TIMELINE_FAILED_BAR_COLOR).toEqual({
            className: 'bg-destructive/70',
            token: '--destructive',
            alpha: 0.7,
        });
        expect(TIMELINE_FAILED_MARKER_COLOR).toEqual({className: 'bg-destructive', token: '--destructive'});
        expect(TIMELINE_INSTALLED_MARKER_COLOR).toEqual({className: 'bg-success', token: '--success'});
    });
});
