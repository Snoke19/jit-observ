import {cleanup, render} from '@testing-library/react';
import {scaleLinear} from 'd3';
import {afterEach, describe, expect, it} from 'vitest';

import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {TimelineRow} from "@/features/workbench/methods/details/view/timeline/TimelineRow.tsx";
import {nmethod, queued, task, timelineEntry} from './timelineEntry.ts';

const TIMELINE_WIDTH_PX = 1000;

const scale = scaleLinear()
    .domain([0, 10])
    .range([0, TIMELINE_WIDTH_PX]);

const compilation = timelineEntry;

function renderBars(entry: CompilationTimelineEntry) {
    return render(
        <TimelineRow
            attemptKey="attempt-1"
            compilation={entry}
            selected={false}
            onSelect={() => {
            }}
            timeScale={scale}
            timelineWidthPx={TIMELINE_WIDTH_PX}
        />,
    );
}

describe('CompilationBars', () => {
    afterEach(cleanup);

    it.each([
        ['queued timestamp', {queued: queued(2.4)}, '240px'],
        ['compilation start timestamp', {task: task(2.5)}, '250px'],
        ['method emission timestamp', {nmethod: nmethod(2.6)}, '260px'],
    ])('renders the fallback marker for a lone %s', (_case, overrides, expectedLeft) => {
        const {container} = renderBars(compilation(overrides));

        const marker = container.querySelector<HTMLElement>('[data-phase="marker"]');

        expect(marker).not.toBeNull();
        expect(marker?.dataset.phase).toBe('marker');
        expect(marker?.style.left).toBe(expectedLeft);

        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
    });

    it('falls back to the queued timestamp when the compile start precedes it', () => {
        const {container} = renderBars(compilation({queued: queued(3), task: task(2)}));

        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')?.style.left).toBe('300px');
        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
    });

    it('falls back to the compile start timestamp when the queue timestamp is missing', () => {
        const {container} = renderBars(compilation({task: task(2)}));

        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')?.style.left).toBe('200px');
        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
    });

    it('renders the interval bars instead of the fallback marker when the timings form an interval', () => {
        const {container} = renderBars(compilation({
            queued: queued(1),
            task: task(2),
            nmethod: nmethod(5),
        }));

        const queueWait = container.querySelector<HTMLElement>('[data-phase="queue-wait"]');
        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(queueWait?.style.left).toBe('100px');
        expect(queueWait?.style.width).toBe('100px');
        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('300px');
        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')).toBeNull();
    });

    it('paints the fallback marker with the outcome colour of the compilation', () => {
        const {container: failed} = renderBars(compilation({taskFailed: true, queued: queued(2)}));
        expect(failed.querySelector<HTMLElement>('[data-phase="marker"]')?.className).toContain('bg-destructive/70');
        expect(failed.querySelector<HTMLElement>('[data-outcome]')?.dataset.outcome).toBe('failed');

        const {container: stale} = renderBars(compilation({stale: true, queued: queued(2)}));
        expect(stale.querySelector<HTMLElement>('[data-phase="marker"]')?.className).toContain('bg-muted-foreground/45');
        expect(stale.querySelector<HTMLElement>('[data-outcome]')?.dataset.outcome).toBe('stale');

        const {container: normal} = renderBars(compilation({queued: queued(2)}));
        expect(normal.querySelector<HTMLElement>('[data-phase="marker"]')?.className).toContain('bg-chart-1');
        expect(normal.querySelector<HTMLElement>('[data-outcome]')?.dataset.outcome).toBe('normal');
    });
});
