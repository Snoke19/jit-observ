import {describe, expect, it} from 'vitest';
import {lifecycleStageStyle} from '@/lib/colors/compilation-lifecycle-colors.ts';

describe('lifecycleStageStyle', () => {
    it('maps Queued and Nmethod to the existing timeline-event tokens', () => {
        expect(lifecycleStageStyle('queued', 'present')).toEqual({
            dot: 'bg-timeline-event-queue',
            title: 'text-timeline-event-queue',
            cardAccent: 'border-t-timeline-event-queue/60',
        });
        expect(lifecycleStageStyle('nmethod', 'present')).toEqual({
            dot: 'bg-timeline-event-nmethod',
            title: 'text-timeline-event-nmethod',
            cardAccent: 'border-t-timeline-event-nmethod/60',
        });
    });

    it('keeps Task neutral and uses semantic tokens for Task Done', () => {
        expect(lifecycleStageStyle('task', 'present').title).toBe('text-foreground');
        expect(lifecycleStageStyle('taskDone', 'present')).toEqual({
            dot: 'bg-success',
            title: 'text-success',
            cardAccent: 'border-t-success/60',
        });
        expect(lifecycleStageStyle('taskDone', 'failed')).toEqual({
            dot: 'bg-destructive',
            title: 'text-destructive',
            cardAccent: 'border-t-destructive/60',
        });
    });

    it('renders absent stages muted regardless of stage', () => {
        const absent = lifecycleStageStyle('queued', 'absent');
        expect(absent).toEqual(lifecycleStageStyle('taskDone', 'absent'));
        expect(absent.title).toContain('text-muted-foreground');
        expect(absent.cardAccent).toBe('');
    });
});
