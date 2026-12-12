import {cleanup, fireEvent, render} from '@testing-library/react';
import {scaleLinear} from 'd3';
import {afterEach, describe, expect, it, vi} from 'vitest';

import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {TimelineRow} from "@/features/workbench/methods/details/view/timeline/TimelineRow.tsx";
import {nmethod, queued, task, taskDone, timelineEntry} from './timelineEntry.ts';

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
    ])('renders the fallback marker for a lone %s', (_case, overrides, expectedLeft) => {
        const {container} = renderBars(compilation(overrides));

        const marker = container.querySelector<HTMLElement>('[data-phase="marker"]');

        expect(marker).not.toBeNull();
        expect(marker?.dataset.phase).toBe('marker');
        expect(marker?.style.left).toBe(expectedLeft);

        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="outcome-installed"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="outcome-failed"]')).toBeNull();
    });

    it('renders an outcome marker instead of a fallback marker for a lone method emission timestamp', () => {
        const {container} = renderBars(compilation({nmethod: nmethod(2.6)}));

        const marker = container.querySelector<HTMLElement>('[data-phase="outcome-installed"]');

        expect(marker).not.toBeNull();
        expect(marker?.className).toContain('bg-success');
        expect(marker?.style.left).toBe('260px');
        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="outcome-failed"]')).toBeNull();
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

    describe('Outcome markers', () => {
        afterEach(cleanup);

        it('renders a green circle at the nmethod stamp for an installed compilation', () => {
            const {container} = renderBars(compilation({taskFailed: false, nmethod: nmethod(5)}));

            const marker = container.querySelector<HTMLElement>('[data-phase="outcome-installed"]');

            expect(marker).not.toBeNull();
            expect(marker?.className).toContain('bg-success');
            expect(marker?.className).toContain('rounded-full');
            expect(marker?.style.left).toBe('500px');
            expect(container.querySelector<HTMLElement>('[data-phase="outcome-failed"]')).toBeNull();
        });

        it('renders a red diamond at the taskDone stamp for a failed compilation', () => {
            const {container} = renderBars(
                compilation({taskFailed: true, taskDone: taskDone(3), nmethod: null}),
            );

            const marker = container.querySelector<HTMLElement>('[data-phase="outcome-failed"]');

            expect(marker).not.toBeNull();
            expect(marker?.className).toContain('bg-destructive');
            expect(marker?.className).toContain('rotate-45');
            expect(marker?.style.left).toBe('300px');
            expect(container.querySelector<HTMLElement>('[data-phase="outcome-installed"]')).toBeNull();
        });

        it('does not render an outcome marker without a terminal event', () => {
            const {container} = renderBars(
                compilation({taskFailed: false, nmethod: null, taskDone: null, queued: queued(2)}),
            );

            expect(container.querySelector<HTMLElement>('[data-phase="outcome-installed"]')).toBeNull();
            expect(container.querySelector<HTMLElement>('[data-phase="outcome-failed"]')).toBeNull();
            // The generic fallback marker is still shown for a lone timestamp.
            expect(container.querySelector<HTMLElement>('[data-phase="marker"]')?.style.left).toBe('200px');
        });

        it('does not render a marker when the terminal timestamp is missing or invalid', () => {
            const {container: noNmethodStamp} = renderBars(
                compilation({taskFailed: false, nmethod: nmethod(null), taskDone: null}),
            );
            expect(noNmethodStamp.querySelector<HTMLElement>('[data-phase="outcome-installed"]')).toBeNull();

            const {container: noTaskDoneStamp} = renderBars(
                compilation({taskFailed: true, taskDone: taskDone(null), nmethod: null}),
            );
            expect(noTaskDoneStamp.querySelector<HTMLElement>('[data-phase="outcome-failed"]')).toBeNull();
        });

        it('places the marker at the actual terminal timestamp, not the extended execution endpoint', () => {
            const {container} = renderBars(
                compilation({taskFailed: false, task: task(2), nmethod: nmethod(2)}),
            );

            const marker = container.querySelector<HTMLElement>('[data-phase="outcome-installed"]');
            const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

            expect(marker?.style.left).toBe('200px');
            // Zero-duration execution gets the minimum width starting at the actual start;
            // the marker stays at the actual timestamp (200px), not beyond the bar endpoint.
            expect(execution?.style.left).toBe('200px');
            expect(execution?.style.width).toBe('3px');
        });

        it('does not alter Queue Wait or Execution geometry when an outcome marker is present', () => {
            const {container} = renderBars(
                compilation({
                    taskFailed: false,
                    queued: queued(1),
                    task: task(2),
                    nmethod: nmethod(5),
                }),
            );

            const queueWait = container.querySelector<HTMLElement>('[data-phase="queue-wait"]');
            const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');
            const marker = container.querySelector<HTMLElement>('[data-phase="outcome-installed"]');

            expect(queueWait?.style.left).toBe('100px');
            expect(queueWait?.style.width).toBe('100px');
            expect(execution?.style.left).toBe('200px');
            expect(execution?.style.width).toBe('300px');
            expect(marker?.style.left).toBe('500px');
        });

        it('still invokes onSelect and reflects selection', () => {
            const onSelect = vi.fn();
            const {container} = render(
                <TimelineRow
                    attemptKey="attempt-1"
                    compilation={compilation({taskFailed: false, nmethod: nmethod(5)})}
                    selected={true}
                    onSelect={onSelect}
                    timeScale={scale}
                    timelineWidthPx={TIMELINE_WIDTH_PX}
                />,
            );

            const row = container.querySelector<HTMLElement>('[data-outcome]');
            expect(row?.dataset.selected).toBe('true');
            fireEvent.click(row!);
            expect(onSelect).toHaveBeenCalledWith('attempt-1');
        });
    });
});
