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

    it('renders a visible queued segment ending at execution start when queued and task timestamps are identical', () => {
        const {container} = renderBars(compilation({
            queued: queued(2),
            task: task(2),
            nmethod: nmethod(5),
        }));

        const queueWait = container.querySelector<HTMLElement>('[data-phase="queue-wait"]');
        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(queueWait).not.toBeNull();
        expect(queueWait?.style.left).toBe('197px');
        expect(queueWait?.style.width).toBe('3px');
        // Execution stays at its real position and is not covered by the queued segment.
        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('300px');
    });

    it('renders a visible queued segment for a very short queued interval without covering execution', () => {
        const {container} = renderBars(compilation({
            queued: queued(2),
            task: task(2.01),
            nmethod: nmethod(5),
        }));

        const queueWait = container.querySelector<HTMLElement>('[data-phase="queue-wait"]');
        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(queueWait).not.toBeNull();
        expect(Number(queueWait?.style.left.replace('px', ''))).toBeCloseTo(198);
        expect(queueWait?.style.width).toBe('3px');
        // Execution stays at its real position (scale(2.01)) and is not covered.
        expect(Number(execution?.style.left.replace('px', ''))).toBeCloseTo(201);
    });

    it('omits the queued segment when the queued stage is missing', () => {
        const {container} = renderBars(compilation({
            queued: null,
            task: task(2),
            nmethod: nmethod(5),
        }));

        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');
        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('300px');
        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')).toBeNull();
    });

    it('keeps a normal execution interval wider than the minimum unchanged', () => {
        const {container} = renderBars(compilation({
            queued: queued(1),
            task: task(2),
            nmethod: nmethod(5),
        }));

        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('300px');
    });

    it('renders a visible execution segment for a very short execution interval', () => {
        const {container} = renderBars(compilation({
            queued: queued(1),
            task: task(2),
            nmethod: nmethod(2.01),
        }));

        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(execution).not.toBeNull();
        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('3px');
    });

    it('renders a visible execution segment when start and end timestamps are identical', () => {
        const {container} = renderBars(compilation({
            queued: queued(1),
            task: task(2),
            nmethod: nmethod(2),
        }));

        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(execution).not.toBeNull();
        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('3px');
    });

    it('omits the execution segment when the timestamps are missing or invalid', () => {
        const {container: missingTask} = renderBars(compilation({task: null, nmethod: nmethod(5)}));
        expect(missingTask.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();

        const {container: missingEmit} = renderBars(compilation({task: task(2), nmethod: null}));
        expect(missingEmit.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();

        const {container: reversed} = renderBars(compilation({task: task(2), nmethod: nmethod(1)}));
        expect(reversed.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
    });

    it('constrains an execution interval near the right timeline boundary', () => {
        const {container} = renderBars(compilation({
            queued: queued(1),
            task: task(9.98),
            nmethod: nmethod(9.99),
        }));

        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(execution).not.toBeNull();
        expect(Number(execution?.style.left.replace('px', ''))).toBeCloseTo(998);
        // Extended toward the minimum width but clamped by the timeline boundary.
        expect(Number(execution?.style.width.replace('px', ''))).toBeCloseTo(2);
    });

    it('keeps queue wait and execution independent', () => {
        const {container} = renderBars(compilation({
            queued: queued(1),
            task: task(2),
            nmethod: nmethod(2.01),
        }));

        const queueWait = container.querySelector<HTMLElement>('[data-phase="queue-wait"]');
        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        // Queue wait keeps its real interval and is not narrowed by execution.
        expect(queueWait?.style.left).toBe('100px');
        expect(queueWait?.style.width).toBe('100px');
        // Execution receives the minimum visual width starting at its actual start.
        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('3px');
    });
});
