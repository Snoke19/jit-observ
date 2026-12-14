import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {EChartsOption} from 'echarts';
import {CompilationTimelineView} from '@/features/workbench/compilation-timeline/view/CompilationTimelineView.tsx';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

const chart = vi.hoisted(() => ({
    setOption: vi.fn(),
    resize: vi.fn(),
    dispose: vi.fn(),
}));

vi.mock('echarts/core', () => ({
    init: () => chart,
    use: vi.fn(),
}));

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

function capturedOption(): EChartsOption {
    const option = chart.setOption.mock.calls.at(-1)?.[0] as EChartsOption | undefined;
    if (!option) throw new Error('expected the chart to receive an option');
    return option;
}

function seriesData(option: EChartsOption): unknown[] {
    const series = Array.isArray(option.series) ? option.series[0] : option.series;
    return (series as { data?: unknown[] }).data ?? [];
}

function onlySeries(option: EChartsOption): {
    showSymbol?: unknown;
    large?: unknown;
    sampling?: unknown;
    step?: unknown
} {
    const series = option.series;
    const first = Array.isArray(series) ? series[0] : series;
    if (!first) throw new Error('expected a chart series');
    return first as { showSymbol?: unknown; large?: unknown; sampling?: unknown; step?: unknown };
}

function axisBounds(option: EChartsOption, axis: 'xAxis' | 'yAxis'): { min?: unknown; max?: unknown } {
    return option[axis] as { min?: unknown; max?: unknown };
}

function tooltipFormatter(option: EChartsOption): (params: unknown) => string {
    const tooltip = option.tooltip as { formatter?: (params: unknown) => string } | undefined;
    if (!tooltip?.formatter) throw new Error('expected a tooltip formatter');
    return tooltip.formatter;
}

function formatTooltip(option: EChartsOption, x: number): string {
    return tooltipFormatter(option)([{value: [x, 0]}]);
}

function eventRows(html: string): number[] {
    return [...html.matchAll(/Event ([\d,]+)/g)].map(match =>
        Number(match[1].replaceAll(',', '')),
    );
}

beforeEach(() => {
    chart.setOption.mockClear();
    vi.stubGlobal('ResizeObserver', undefined);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

describe('CompilationTimelineView', () => {
    it('shows the page heading', () => {
        render(<CompilationTimelineView events={[]}/>);

        expect(screen.getByRole('heading', {name: 'Compilation Timeline'})).toBeTruthy();
    });

    it('plots chronological indexes as [timestamp, index] series data', () => {
        render(<CompilationTimelineView events={[
            nmethod(1, '9'),
            event('QUEUE', 2, '2'),
            nmethod(3, '5'),
        ]}/>);

        expect(seriesData(capturedOption())).toEqual([[1, 1], [2, 2], [3, 3]]);
    });

    it('keeps every point that shares a timestamp', () => {
        render(<CompilationTimelineView events={[
            event('QUEUE', 1.25, '12'),
            nmethod(1.25, '13'),
            nmethod(1.3, '14'),
        ]}/>);

        const data = seriesData(capturedOption());
        expect(data).toHaveLength(3);
        expect(data[0]).toEqual([1.25, 1]);
        expect(data[1]).toEqual([1.25, 2]);
    });

    it('pads the y axis above the last point', () => {
        render(<CompilationTimelineView events={[
            nmethod(0, '9'),
            nmethod(10, '2'),
            nmethod(20, '5'),
        ]}/>);

        const yAxis = axisBounds(capturedOption(), 'yAxis');
        expect(yAxis.min).toBe(0);
        expect(yAxis.max).toBe(5);
    });

    it('pads the y axis by five percent for a large event count', () => {
        render(<CompilationTimelineView events={
                                            Array.from({length: 200}, (_, index) => nmethod(index * 0.5, String(index + 1)))
                                        }/>);

        const option = capturedOption();
        const yAxis = axisBounds(option, 'yAxis');
        expect(yAxis.max).toBe(210);
        expect(seriesData(option)).toHaveLength(200);
    });

    it('pads the x axis proportionally with a one-second minimum and starts at zero', () => {
        const {rerender} = render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(90, '2')]}/>);

        let xAxis = axisBounds(capturedOption(), 'xAxis');
        expect(xAxis.min).toBe(0);
        expect(xAxis.max).toBeCloseTo(94.5, 9);

        rerender(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(0.5, '2')]}/>);

        xAxis = axisBounds(capturedOption(), 'xAxis');
        expect(xAxis.min).toBe(0);
        expect(xAxis.max).toBeCloseTo(1.5, 9);
    });

    it('pads both axes for a single-event session', () => {
        render(<CompilationTimelineView events={[event('QUEUE', 4, '7')]}/>);

        const option = capturedOption();
        expect(axisBounds(option, 'xAxis').min).toBe(0);
        expect(axisBounds(option, 'xAxis').max).toBeCloseTo(5, 9);
        expect(axisBounds(option, 'yAxis').min).toBe(0);
        expect(axisBounds(option, 'yAxis').max).toBe(3);
    });

    it('formats axis labels from the chart formatters', () => {
        render(<CompilationTimelineView events={[
            nmethod(0, '9'),
            nmethod(90, '2'),
        ]}/>);

        const option = capturedOption();
        const xAxis = option.xAxis as { axisLabel?: { formatter?: (value: number) => string } };
        const yAxis = option.yAxis as { axisLabel?: { formatter?: (value: number) => string } };
        expect(xAxis.axisLabel?.formatter?.(0)).toBe('0 s');
        expect(xAxis.axisLabel?.formatter?.(90)).toBe('1.5 min');
        expect(yAxis.axisLabel?.formatter?.(1)).toBe('1');
        expect(yAxis.axisLabel?.formatter?.(1234)).toBe('1,234');
    });

    it('shows symbols only up to eighty points', () => {
        const {rerender} = render(<CompilationTimelineView events={[
            nmethod(0, '1'),
            nmethod(1, '2'),
        ]}/>);

        expect(onlySeries(capturedOption()).showSymbol).toBe(true);

        rerender(<CompilationTimelineView events={
                                              Array.from({length: 81}, (_, index) => nmethod(index, String(index + 1)))
                                          }/>);

        expect(onlySeries(capturedOption()).showSymbol).toBe(false);
    });

    it('keeps every point of a large dataset without lossy sampling', () => {
        const {rerender} = render(<CompilationTimelineView events={[
            nmethod(0, '1'),
            nmethod(1, '2'),
        ]}/>);

        let series = onlySeries(capturedOption());
        expect(series.large).toBeUndefined();
        expect(series.sampling).toBe('none');
        expect(series.step).toBe('end');

        rerender(<CompilationTimelineView events={
                                              Array.from({length: 2001}, (_, index) => nmethod(index, String(index + 1)))
                                          }/>);

        series = onlySeries(capturedOption());
        expect(series.large).toBeUndefined();
        expect(series.sampling).toBe('none');

        const data = seriesData(capturedOption());
        expect(data).toHaveLength(2001);
        expect(data[0]).toEqual([0, 1]);
        expect(data[2000]).toEqual([2000, 2001]);
        expect(new Set(data.map(point => (point as number[])[1])).size).toBe(2001);
    });

    it('configures horizontal inside and slider zoom without touching the y axis', () => {
        render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(10, '2')]}/>);

        const dataZoom = capturedOption().dataZoom as Array<Record<string, unknown>>;
        expect(dataZoom).toEqual([
            expect.objectContaining({
                type: 'inside',
                xAxisIndex: 0,
                filterMode: 'none',
                zoomOnMouseWheel: true,
                moveOnMouseMove: true,
                moveOnMouseWheel: false,
            }),
            expect.objectContaining({type: 'slider', xAxisIndex: 0}),
        ]);
        expect(dataZoom.every(zoom => zoom.yAxisIndex === undefined)).toBe(true);
    });

    it('lists at most ten events and reports overflow for many events at one timestamp', () => {
        const events: CompilationTimelineEvent[] = Array.from({length: 25}, (_, index) =>
            nmethod(5, String(index + 1)),
        );
        render(<CompilationTimelineView events={events}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('5 s');
        expect(html).toContain('25 events at this time');
        expect(eventRows(html)).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10]);
        expect(html).toContain('…and 15 more');
        expect(html).not.toContain('Event 11');
    });

    it('shows no summary or overflow line for a single event at a timestamp', () => {
        render(<CompilationTimelineView events={[event('QUEUE', 60, '7')]}/>);

        const html = formatTooltip(capturedOption(), 60);

        expect(html).toContain('1 min');
        expect(eventRows(html)).toEqual([1]);
        expect(html).not.toContain('events at this time');
        expect(html).not.toContain('more');
    });

    it('only lists events at the hovered timestamp', () => {
        render(<CompilationTimelineView events={[
            nmethod(1, '1'),
            nmethod(2, '2'),
            nmethod(2, '3'),
            nmethod(3, '4'),
        ]}/>);

        const html = formatTooltip(capturedOption(), 2);

        expect(html).toContain('2 s');
        expect(html).toContain('2 events at this time');
        expect(eventRows(html)).toEqual([2, 3]);
        expect(html).not.toContain('more');
    });

    it('returns an empty tooltip for values without plotted points', () => {
        render(<CompilationTimelineView events={[nmethod(1, '1')]}/>);

        const format = tooltipFormatter(capturedOption());
        expect(format([{value: [999, 1]}])).toBe('');
        expect(format([{value: 'not-an-array'}])).toBe('');
        expect(format([{value: [1]}])).toBe('');
        expect(format([{value: [Number.NaN, 1]}])).toBe('');
        expect(format({value: [1, 1]})).toContain('Event 1');
        expect(format([])).toBe('');
        expect(format(undefined)).toBe('');
    });

    it('notes dropped events in plural form', () => {
        render(<CompilationTimelineView events={[
            nmethod(1, '1'),
            event('QUEUE', null, '2'),
            event('NMETHOD', Number.NaN, '3'),
        ]}/>);

        expect(screen.getByText('2 events without a valid timestamp were excluded.')).toBeTruthy();
    });

    it('notes a dropped event in singular form', () => {
        render(<CompilationTimelineView events={[
            nmethod(1, '1'),
            event('QUEUE', null, '2'),
        ]}/>);

        expect(screen.getByText('1 event without a valid timestamp was excluded.')).toBeTruthy();
    });

    it('shows an empty state when no event has a valid timestamp', () => {
        const {container} = render(<CompilationTimelineView events={[
            event('QUEUE', null, '7'),
            event('NMETHOD', Number.NaN, '8'),
        ]}/>);

        expect(screen.getByText('No compilation events with a valid timestamp to plot for this session.')).toBeTruthy();
        expect(container.querySelector('[role="img"]')).toBeNull();
        expect(chart.setOption).not.toHaveBeenCalled();
    });

    it('shows a recorded-empty state for an empty session', () => {
        render(<CompilationTimelineView events={[]}/>);

        expect(screen.getByText('No compilation events recorded for this session.')).toBeTruthy();
        expect(chart.setOption).not.toHaveBeenCalled();
    });
});
