import {cleanup, render} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {scaleLinear} from 'd3';
import MethodTimeline from '@/features/workbench/methods/details/view/MethodTimeline.tsx';
import {computeInterval} from '@/features/workbench/methods/details/view/intervalGeometry.ts';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');
const clientHeightDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientHeight');

afterEach(() => {
    cleanup();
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
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {configurable: true, value: 1000});
    Object.defineProperty(HTMLElement.prototype, 'clientHeight', {configurable: true, value: 400});
}

describe('MethodTimeline compilation intervals', () => {
    const scale = scaleLinear().domain([0, 10]).range([0, 100]);

    it.each([
        ['normal', 2, 5, {startPx: 20, widthPx: 30}],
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

    it('positions queue and execution bars on their event timestamps', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[makeEntry('1', 1, 3, 8), makeEntry('2', 0, 5, 5)]}/>,
        );

        const queue = [...container.querySelectorAll<HTMLElement>('[data-phase="queue-wait"]')];
        const execution = [...container.querySelectorAll<HTMLElement>('[data-phase="execution"]')];

        expect(queue).toHaveLength(2);
        expect(queue[0].style.left).toBe('125px');
        expect(queue[0].style.width).toBe('250px');
        expect(execution).toHaveLength(2);
        expect(execution[0].style.left).toBe('375px');
        expect(execution[0].style.width).toBe('625px');
        expect(execution[1].style.width).toBe('2px');
        expect(queue[0].className).toContain('bg-warning/45');
        expect(execution[0].className).toContain('bg-chart-1');
    });

    it('omits markers at the boundary when no visible width remains', () => {
        setContainerSize();
        const {container} = render(
            <MethodTimeline entries={[makeEntry('end', 8, 8, 8)]}/>,
        );

        expect(container.querySelectorAll('[data-phase]')).toHaveLength(0);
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
    });
});
