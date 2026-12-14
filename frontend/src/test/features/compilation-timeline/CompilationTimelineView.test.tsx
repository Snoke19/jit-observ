import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {CompilationTimelineView} from '@/features/workbench/compilation-timeline/view/CompilationTimelineView.tsx';
import {PLOT_PADDING_RIGHT_PX} from '@/features/workbench/methods/details/view/timeline/model/constants.ts';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

const VIEWPORT_WIDTH = 1000;
const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');

function event(
    type: CompilationTimelineEvent['type'],
    timestampSeconds: number | null,
    compileId: string | null,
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

function nmethod(timestampSeconds: number, compileId: string): CompilationTimelineEvent {
    return event('NMETHOD', timestampSeconds, compileId);
}

function linePath(container: HTMLElement): SVGPathElement {
    const path = container.querySelector<SVGPathElement>('[data-line]');
    if (!path) throw new Error('expected a line path');
    return path;
}

function xAxis(container: HTMLElement): HTMLElement {
    const axis = container.querySelector<HTMLElement>('[data-axis="x"]');
    if (!axis) throw new Error('expected the x axis');
    return axis;
}

function xLabels(container: HTMLElement): string[] {
    return [...xAxis(container).querySelectorAll('span')].map(span => span.textContent ?? '');
}

function xPositions(container: HTMLElement): number[] {
    return [...xAxis(container).querySelectorAll<HTMLElement>('[style]')]
        .map(element => Number.parseFloat(element.style.left))
        .filter(Number.isFinite);
}

function yLabels(): string[] {
    return [...screen.getByRole('img').querySelectorAll('[data-axis="y"] text')]
        .map(text => text.textContent ?? '');
}

function yCoordinates(path: SVGPathElement): number[] {
    return [...(path.getAttribute('d') ?? '').matchAll(/[ML][-\d.]+,([-\d.]+)/g)].map(match => Number(match[1]));
}

beforeEach(() => {
    vi.stubGlobal('ResizeObserver', undefined);
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
        configurable: true,
        get: () => VIEWPORT_WIDTH,
    });
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
});

describe('CompilationTimelineView', () => {
    it('shows the page heading', () => {
        render(<CompilationTimelineView events={[]}/>);

        expect(screen.getByRole('heading', {name: 'Compilation Timeline'})).toBeTruthy();
    });

    it('draws one data line with both axes', () => {
        const {container} = render(<CompilationTimelineView events={[
            nmethod(0, '9'),
            nmethod(10, '2'),
            nmethod(20, '5'),
        ]}/>);

        const svg = screen.getByRole('img', {name: /JIT compilation events/});

        expect(svg.querySelectorAll('[data-line]')).toHaveLength(1);
        expect(xLabels(container).length).toBeGreaterThan(0);
        expect(yLabels().length).toBeGreaterThan(0);
        expect(svg.querySelectorAll('circle, rect')).toHaveLength(0);
        expect(svg.innerHTML).not.toContain('NaN');
        expect(xAxis(container).innerHTML).not.toContain('NaN');
    });

    it('labels the x axis with unit-aware session timestamps', () => {
        const {container} = render(<CompilationTimelineView events={[
            nmethod(0, '9'),
            nmethod(10, '2'),
            nmethod(20, '5'),
        ]}/>);

        const labels = xLabels(container);
        console.log('X LABELS ' + JSON.stringify(labels));

        expect(labels).toContain('0 s');
        expect(labels).toContain('10 s');
        expect(labels).toContain('20 s');
        expect(labels.every(label => /^[\d,.]+ (ms|s|min)$/.test(label))).toBe(true);
    });

    it('places the x axis ticks on the same time scale as the line', () => {
        const {container} = render(<CompilationTimelineView events={[
            nmethod(0, '9'),
            nmethod(10, '2'),
            nmethod(20, '5'),
        ]}/>);

        const positions = xPositions(container);

        expect(Math.min(...positions)).toBe(0);
        expect(Math.max(...positions)).toBe(VIEWPORT_WIDTH - PLOT_PADDING_RIGHT_PX);
    });

    it('labels the y axis with integral event indexes, not compile ids', () => {
        render(<CompilationTimelineView events={[
            nmethod(0, '9'),
            nmethod(10, '2'),
            nmethod(20, '5'),
        ]}/>);

        expect(yLabels()).toEqual(['1', '2', '3']);
    });

    it('plots the chronological event index, not the compile id', () => {
        const {container} = render(<CompilationTimelineView events={[
            nmethod(1, '9'),
            event('QUEUE', 2, '2'),
            nmethod(3, '5'),
        ]}/>);

        const [first, second, third] = yCoordinates(linePath(container));

        expect(third).toBeLessThan(second);
        expect(second).toBeLessThan(first);
    });

    it('keeps every point that shares a timestamp', () => {
        const {container} = render(<CompilationTimelineView events={[
            event('QUEUE', 1.25, '12'),
            nmethod(1.25, '13'),
            nmethod(1.3, '14'),
        ]}/>);

        const d = linePath(container).getAttribute('d') ?? '';

        expect(d.match(/L/g)).toHaveLength(2);
        expect(d).toMatch(/^M([\d.]+),[\d.]+L\1,/);
    });

    it('shows a single event with its axes as a visible point', () => {
        const {container} = render(<CompilationTimelineView events={[event('QUEUE', 60, '7')]}/>);

        const path = linePath(container);
        const labels = xLabels(container);

        expect(path.getAttribute('d')).toMatch(/^M[-\d.]+,[-\d.]+Z$/);
        expect(path.getAttribute('stroke-linecap')).toBe('round');
        expect(labels).toContain('0 s');
        expect(labels).toContain('60 s');
        expect(yLabels()).toEqual(['1']);
    });

    it('supports a zero timestamp', () => {
        const {container} = render(<CompilationTimelineView events={[
            event('QUEUE', 0, '7'),
            nmethod(30, '8'),
        ]}/>);

        const d = linePath(container).getAttribute('d') ?? '';

        expect(d).toMatch(/^M0,/);
        expect(xLabels(container)).toContain('0 s');
        expect(d).not.toContain('NaN');
    });

    it('keeps index ticks integral and sparse for a large event count', () => {
        const {container} = render(<CompilationTimelineView events={
                                                                Array.from({length: 200}, (_, index) => nmethod(index * 0.5, String(index + 1)))
                                                            }/>);

        const labels = yLabels();

        expect(labels.length).toBeGreaterThan(1);
        expect(labels.length).toBeLessThanOrEqual(8);
        expect(labels.every(label => /^\d[\d,]*$/.test(label))).toBe(true);
        expect(linePath(container).getAttribute('d')?.match(/L/g)).toHaveLength(199);
        expect(xLabels(container).every(label => /^[\d,.]+ (ms|s|min)$/.test(label))).toBe(true);
    });

    it('shows an empty state when no event has a valid timestamp', () => {
        const {container} = render(<CompilationTimelineView events={[
            event('QUEUE', null, '7'),
            event('NMETHOD', Number.NaN, '8'),
        ]}/>);

        expect(screen.getByText('No compilation events with a valid timestamp to plot for this session.')).toBeTruthy();
        expect(container.querySelector('svg')).toBeNull();
        expect(container.querySelector('[data-axis="x"]')).toBeNull();
    });
});
