import {cleanup, render} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {scaleLinear} from 'd3';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';
import {computeInterval} from '@/features/workbench/methods/details/hooks/intervalGeometry.ts';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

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
    return {
        compileId,
        failureReason: null,
        failed: false,
        stale: false,
        emitted: true,
        compiler: 'C2',
        compilationKind: null,
        level: 'LEVEL_4',
        queuedSeconds,
        compileStartSeconds,
        methodEmitSeconds,
        iicount: null,
        nativeSize: null,
    };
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

    it('positions queue and execution bars on their event timestamps', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[makeEntry('1', 1, 3, 8), makeEntry('2', 0, 5, 5)]}/>,
        );

        const queue = [...container.querySelectorAll<HTMLElement>('[data-phase="queue-wait"]')];
        const execution = [...container.querySelectorAll<HTMLElement>('[data-phase="execution"]')];
        const unitPx = Number.parseFloat(queue[0].style.left);

        expect(queue).toHaveLength(2);
        expect(queue[0].style.width).toBe(`${unitPx * 2}px`);
        expect(execution).toHaveLength(2);
        expect(Number.parseFloat(execution[0].style.left)).toBeCloseTo(unitPx * 3);
        expect(Number.parseFloat(execution[0].style.width)).toBeCloseTo(unitPx * 5);
        expect(execution[1].style.width).toBe('2px');
        expect(queue[0].className).toContain('bg-warning/45');
        expect(execution[0].className).toContain('bg-chart-1');
    });

    it('keeps a zero-duration final event inside the track padding', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[makeEntry('end', 8, 8, 8)]}/>,
        );

        const bars = [...container.querySelectorAll<HTMLElement>('[data-phase]')];
        const trackWidth = Number.parseFloat(container.querySelector('.overflow-auto > div')?.getAttribute('style')
            ?.match(/width:\s*([\d.]+)px/)?.[1] ?? '0');
        expect(bars).toHaveLength(2);
        expect(bars.every(bar => Number.parseFloat(bar.style.left) < trackWidth
            && Number.parseFloat(bar.style.left) + Number.parseFloat(bar.style.width) <= trackWidth)).toBe(true);
    });

    it('keeps a single timestamp at zero visible without stretching its time domain', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[makeEntry('zero', 0, 0, 0)]}/>,
        );

        const bars = [...container.querySelectorAll<HTMLElement>('[data-phase]')];
        expect(bars).toHaveLength(2);
        expect(bars.every(bar => bar.style.left === '0px' && bar.style.width === '2px')).toBe(true);
        expect(container.innerHTML).not.toMatch(/NaN|Infinity/);
    });

    it('omits intervals with missing, invalid, or reversed timestamps', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[
                makeEntry('missing', null, 2, null),
                makeEntry('negative', -1, 2, 4),
                makeEntry('non-finite', 1, Number.NaN, 4),
                makeEntry('reversed', 5, 4, 3),
                makeEntry('valid', 1, 2, 4),
            ]}/>,
        );

        expect(container.querySelectorAll('[data-phase="queue-wait"]')).toHaveLength(1);
        expect(container.querySelectorAll('[data-phase="execution"]')).toHaveLength(2);
        expect(container.querySelector('[aria-label="Compilation reversed, timestamp details"]')).not.toBeNull();
    });

    it('renders only the known queue interval for an incomplete failed compilation', () => {
        setContainerSize();
        const failed = {
            ...makeEntry('failed', 1, 3, null),
            failed: true,
            failureReason: 'compiler error',
        };
        const {container} = render(<MethodTimeline entries={[failed]}/>);

        expect(container.querySelectorAll('[data-phase="queue-wait"]')).toHaveLength(1);
        expect(container.querySelectorAll('[data-phase="execution"]')).toHaveLength(0);
        expect(container.querySelector('[data-outcome="failed"]')).not.toBeNull();
    });

    it('keeps marker-only incomplete attempts inspectable without inventing an interval', () => {
        setContainerSize();
        const incomplete = {
            ...makeEntry('failed', 1, null, null),
            failed: true,
            failureReason: 'compiler error',
        };
        const startOnly = makeEntry('start-only', null, 2, null);
        const {container} = render(
            <MethodTimeline entries={[incomplete, startOnly, makeEntry('later', 0, 2, 2)]}/>,
        );
        const failedRow = container.querySelector('[data-outcome="failed"]')!;

        expect(failedRow.querySelector('[data-phase]')).toBeNull();
        expect(failedRow.querySelector('[aria-label="Compilation failed, failed, timestamp details"]')).not.toBeNull();
        expect(container.querySelector('[aria-label="Compilation start-only, timestamp details"]')).not.toBeNull();
    });

    it('prefers compile start, then queue, then emission for marker-only attempts', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[
                makeEntry('start-only', null, 2, null),
                makeEntry('start-over-queue', 3, 2, null),
                makeEntry('queue-over-emission', 3, null, 5),
            ]}/>,
        );
        const markerCenter = (compileId: string) => {
            const marker = container.querySelector<HTMLButtonElement>(
                `[aria-label="Compilation ${compileId}, timestamp details"]`,
            )!;
            return Number.parseFloat(marker.style.left) + Number.parseFloat(marker.style.width) / 2;
        };

        expect(markerCenter('start-over-queue')).toBeCloseTo(markerCenter('start-only'), 5);
        expect(markerCenter('queue-over-emission')).toBeGreaterThan(markerCenter('start-over-queue'));
    });

    it('keeps attempts without usable timestamps in the list without creating timeline hit areas', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[
                makeEntry('unknown-time', null, null, null),
                makeEntry('invalid-time', -1, Number.NaN, Number.POSITIVE_INFINITY),
            ]}/>,
        );

        expect(container.querySelectorAll('[role="listitem"]')).toHaveLength(2);
        expect(container.querySelector('[data-phase]')).toBeNull();
        expect(container.querySelector('[data-tooltip-phase]')).toBeNull();
        expect(container.innerHTML).not.toMatch(/NaN|Infinity/);
    });
});
