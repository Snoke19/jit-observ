import {cleanup, render} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {scaleLinear} from 'd3';
import {computeInterval} from '@/features/workbench/methods/details/view/timeline/model/geometry.ts';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import MethodTimeline from "@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx";
import {nmethod, queued, task, timelineEntry} from './timelineEntry.ts';

const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');
const clientHeightDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientHeight');

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
    if (clientHeightDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientHeight', clientHeightDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientHeight?: number }).clientHeight;
    }
});

function makeEntry(
    compileId: string,
    queuedSeconds: number | null,
    compileStartSeconds: number | null,
    methodEmitSeconds: number | null,
): CompilationTimelineEntry {
    return timelineEntry({
        compileId,
        queued: queued(queuedSeconds),
        task: task(compileStartSeconds),
        nmethod: nmethod(methodEmitSeconds),
    });
}

function setContainerSize() {
    vi.stubGlobal('ResizeObserver', undefined);
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {configurable: true, value: 1000});
    Object.defineProperty(HTMLElement.prototype, 'clientHeight', {configurable: true, value: 400});
}

describe('MethodTimeline compilation intervals', () => {
    const scale = scaleLinear().domain([0, 10]).range([0, 100]);

    it.each([
        ['normal', 2, 5, {startPx: 20, widthPx: 30}],
        ['zero duration at the left edge', 0, 0, {startPx: 0, widthPx: 2}],
        ['zero duration', 5, 5, {startPx: 50, widthPx: 2}],
        ['very short', 5, 5.01, {startPx: 50, widthPx: 2}],
        ['ending beyond boundary', 8, 12, {startPx: 80, widthPx: 20}],
        ['within one pixel of boundary', 9.9, 10, {startPx: 99, widthPx: 1}],
    ])('computes a %s interval without shifting its start', (_case, start, end, expected) => {
        expect(computeInterval(start, end, scale, 100)).toEqual(expected);
    });

    it.each([
        ['at the right boundary', 10, 10],
        ['beyond the right boundary', 10.1, 11],
        ['missing start', null, 1],
        ['missing end', 1, null],
        ['negative timestamp', -1, 2],
        ['non-finite timestamp', 1, Number.NaN],
        ['reversed timestamps', 2, 1],
    ])('omits intervals starting %s', (_case, start, end) => {
        expect(computeInterval(start, end, scale, 100)).toBeNull();
    });

    it('clips finite scale coordinates to the track and rejects invalid geometry', () => {
        const partlyClipped = scaleLinear().domain([0, 10]).range([-50, 150]);
        expect(computeInterval(2, 4, partlyClipped, 100)).toEqual({startPx: 0, widthPx: 30});
        expect(computeInterval(2, 4, scale, Number.NaN)).toBeNull();

        const invalidScale = scaleLinear().domain([0, 10]).range([Number.NaN, Number.POSITIVE_INFINITY]);
        expect(computeInterval(2, 4, invalidScale, 100)).toBeNull();
    });

    it('keeps a zero-duration final event inside the track padding', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[makeEntry('end', 8, 8, 8)]}/>,
        );

        const bars = [...container.querySelectorAll<HTMLElement>('[data-phase]')];
        const trackWidth = Number.parseFloat(container.querySelector('.overflow-auto > div')?.getAttribute('style')
            ?.match(/width:\s*([\d.]+)px/)?.[1] ?? '0');
        // queue-wait + execution bars plus the installed outcome marker at the event timestamp.
        expect(bars).toHaveLength(3);
        expect(bars.every(bar => Number.parseFloat(bar.style.left) < trackWidth
            && Number.parseFloat(bar.style.left) + Number.parseFloat(bar.style.width || '0') <= trackWidth)).toBe(true);
    });

    it('keeps a single timestamp at zero visible without stretching its time domain', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[makeEntry('zero', 0, 0, 0)]}/>,
        );

        const bars = [...container.querySelectorAll<HTMLElement>('[data-phase]')];
        const trackWidth = Number.parseFloat(container.querySelector('.overflow-auto > div')?.getAttribute('style')
            ?.match(/width:\s*([\d.]+)px/)?.[1] ?? '0');
        // queue-wait + execution bars plus the installed outcome marker at the origin.
        expect(bars).toHaveLength(3);
        expect(bars.every(bar => bar.style.left === '0px')).toBe(true);
        expect(bars.every(bar => Number.parseFloat(bar.style.left)
            + Number.parseFloat(bar.style.width || '0') <= trackWidth)).toBe(true);
        // The execution bar stays visible at the origin with its minimum width.
        const execution = bars.find(bar => bar.dataset.phase === 'execution');
        expect(execution?.style.left).toBe('0px');
        expect(Number(execution?.style.width.replace('px', ''))).toBeGreaterThan(0);
        // The installed outcome marker sits at the actual terminal timestamp (0px).
        const outcome = bars.find(bar => bar.dataset.phase === 'outcome-installed');
        expect(outcome?.style.left).toBe('0px');
        expect(container.innerHTML).not.toMatch(/NaN|Infinity/);
    });

    it('renders only the known queue interval for an incomplete failed compilation', () => {
        setContainerSize();
        const failed = {
            ...makeEntry('failed', 1, 3, null),
            taskFailed: true,
            failureReason: 'compiler error',
        };
        const {container} = render(<MethodTimeline entries={[failed]}/>);

        expect(container.querySelectorAll('[data-phase="queue-wait"]')).toHaveLength(1);
        expect(container.querySelectorAll('[data-phase="execution"]')).toHaveLength(0);
        expect(container.querySelector('[data-outcome="failed"]')).not.toBeNull();
    });
});
