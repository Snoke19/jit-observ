import {cleanup, render} from '@testing-library/react';
import {scaleLinear} from 'd3';
import {afterEach, describe, expect, it} from 'vitest';

import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {TimelineRow} from '@/features/workbench/methods/details/view/timeline/TimelineRow.tsx';

const TIMELINE_WIDTH_PX = 1000;

const scale = scaleLinear()
    .domain([0, 10])
    .range([0, TIMELINE_WIDTH_PX]);

function compilation(overrides: Partial<CompilationTimelineEntry> = {}): CompilationTimelineEntry {
    return {
        compileId: '1',
        failureReason: null,
        failed: false,
        stale: false,
        emitted: true,
        compiler: 'C2',
        compilationKind: null,
        level: 'LEVEL_4',
        queuedSeconds: null,
        compileStartSeconds: null,
        methodEmitSeconds: null,
        iicount: null,
        nativeSize: null,
        ...overrides,
    };
}

function renderBars(entry: CompilationTimelineEntry) {
    return render(
        <TimelineRow
            compilation={entry}
            timeScale={scale}
            timelineWidthPx={TIMELINE_WIDTH_PX}
        />,
    );
}

describe('CompilationBars', () => {
    afterEach(cleanup);

    it.each([
        ['queued timestamp', {queuedSeconds: 2.4}, '240px'],
        ['compilation start timestamp', {compileStartSeconds: 2.5}, '250px'],
        ['method emission timestamp', {methodEmitSeconds: 2.6}, '260px'],
    ])('renders the fallback marker for a lone %s', (_case, overrides, expectedLeft) => {
        const {container} = renderBars(compilation(overrides));

        const marker = container.querySelector<HTMLElement>('[data-phase="marker"]');

        console.log("marker?.style.width: ", marker)

        expect(marker).not.toBeNull();
        expect(marker?.dataset.phase).toBe('marker');
        expect(marker?.style.left).toBe(expectedLeft);

        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
    });

    it('falls back to the queued timestamp when the compile start precedes it', () => {
        const {container} = renderBars(compilation({queuedSeconds: 3, compileStartSeconds: 2}));

        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')?.style.left).toBe('300px');
        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
    });

    it('falls back to the compile start timestamp when the queue timestamp is missing', () => {
        const {container} = renderBars(compilation({compileStartSeconds: 2}));

        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')?.style.left).toBe('200px');
        expect(container.querySelector<HTMLElement>('[data-phase="queue-wait"]')).toBeNull();
        expect(container.querySelector<HTMLElement>('[data-phase="execution"]')).toBeNull();
    });

    it('renders the interval bars instead of the fallback marker when the timings form an interval', () => {
        const {container} = renderBars(compilation({
            queuedSeconds: 1,
            compileStartSeconds: 2,
            methodEmitSeconds: 5,
        }));

        const queueWait = container.querySelector<HTMLElement>('[data-phase="queue-wait"]');
        const execution = container.querySelector<HTMLElement>('[data-phase="execution"]');

        expect(queueWait?.style.left).toBe('100px');
        expect(queueWait?.style.width).toBe('100px');
        expect(execution?.style.left).toBe('200px');
        expect(execution?.style.width).toBe('300px');
        expect(container.querySelector<HTMLElement>('[data-phase="marker"]')).toBeNull();
    });

    it.each([
        ['missing', {}],
        ['negative', {queuedSeconds: -1}],
        ['non-finite', {queuedSeconds: Number.NaN}],
        ['beyond the track', {queuedSeconds: 12}],
    ])('renders nothing for %s timestamps', (_case, overrides) => {
        const {container} = renderBars(compilation(overrides));

        expect(container.querySelector<HTMLElement>('[data-phase]')).toBeNull();
        expect(container.innerHTML).toBe('');
    });

    it('paints the fallback marker with the outcome colour of the compilation', () => {
        const {container: failed} = renderBars(compilation({failed: true, queuedSeconds: 2}));
        expect(failed.querySelector<HTMLElement>('[data-phase="marker"]')?.className).toContain('bg-destructive/70');
        expect(failed.querySelector<HTMLElement>('[data-outcome]')?.dataset.outcome).toBe('failed');

        const {container: stale} = renderBars(compilation({stale: true, queuedSeconds: 2}));
        expect(stale.querySelector<HTMLElement>('[data-phase="marker"]')?.className).toContain('bg-muted-foreground/45');
        expect(stale.querySelector<HTMLElement>('[data-outcome]')?.dataset.outcome).toBe('stale');

        const {container: normal} = renderBars(compilation({queuedSeconds: 2}));
        expect(normal.querySelector<HTMLElement>('[data-phase="marker"]')?.className).toContain('bg-chart-1');
        expect(normal.querySelector<HTMLElement>('[data-outcome]')?.dataset.outcome).toBe('normal');
    });
});
