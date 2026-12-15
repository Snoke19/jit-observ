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
    step?: unknown;
    areaStyle?: unknown
} {
    const series = option.series;
    const first = Array.isArray(series) ? series[0] : series;
    if (!first) throw new Error('expected a chart series');
    return first as { showSymbol?: unknown; large?: unknown; sampling?: unknown; step?: unknown; areaStyle?: unknown };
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

    it('leaves the x axis maximum at dataMax without artificial padding', () => {
        const {rerender} = render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(90, '2')]}/>);

        expect(axisBounds(capturedOption(), 'xAxis').max).toBe('dataMax');

        rerender(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(0.5, '2')]}/>);

        expect(axisBounds(capturedOption(), 'xAxis').max).toBe('dataMax');
    });

    it('pads the y axis for a single-event session', () => {
        render(<CompilationTimelineView events={[event('QUEUE', 4, '7')]}/>);

        const option = capturedOption();
        expect(axisBounds(option, 'yAxis').min).toBe(0);
        expect(axisBounds(option, 'yAxis').max).toBe(3);
    });

    it('draws an animated step line with area fill', () => {
        render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(1, '2')]}/>);

        const option = capturedOption();
        expect(option.animation).toBe(true);
        expect(option.animationDuration).toBe(450);
        expect(option.animationEasing).toBe('cubicOut');
        expect(onlySeries(option).areaStyle).toEqual({opacity: 0.12});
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

    it('caps the tooltip width so long method names wrap instead of overflowing', () => {
        render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(10, '2')]}/>);

        const tooltip = capturedOption().tooltip as { extraCssText?: unknown };
        expect(tooltip.extraCssText).toContain('max-width: min(420px');
        expect(tooltip.extraCssText).toContain('overflow-wrap: anywhere');
        // Overrides ECharts' hard-coded `white-space: nowrap` on the tooltip.
        expect(tooltip.extraCssText).toContain('white-space: normal');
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

    it('renders type, method, compile id and classification for each event', () => {
        const queued: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-queued',
                methodName: 'min',
                signature: 'java.lang.Math',
                returnTypeName: 'double',
                paramTypeNames: ['double', 'double'],
            },
        };
        const emitted: CompilationTimelineEvent = {
            ...event('NMETHOD', 5, '42'),
            method: {
                methodId: 'm-emitted',
                methodName: 'indexOf',
                signature: 'java.lang.String',
                returnTypeName: 'int',
                paramTypeNames: ['int'],
            },
            compiler: 'C2',
            level: 'LEVEL_4',
            compilationKind: 'OSR',
        };
        const events = [queued, emitted, event('QUEUE', 6, '46')];
        render(<CompilationTimelineView events={events}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('5 s');
        expect(html).toContain('2 events at this time');
        expect(html).toContain('Event 1');
        expect(html).toContain('QUEUE');
        expect(html).toContain('title="double java.lang.Math.min(double, double)"');
        expect(html).toContain('>min</span>');
        expect(html).toContain('>java.lang.</span>');
        expect(html).toContain('>Math</span>');
        expect(html).toContain('Compile ID: 45');
        expect(html).toContain('Event 2');
        expect(html).toContain('NMETHOD');
        expect(html).toContain('title="int java.lang.String.indexOf(int)"');
        expect(html).toContain('>String</span>');
        expect(html).toContain('>indexOf</span>');
        expect(html).toContain('Compile ID: 42');
        expect(html).toContain('C2');
        expect(html).toContain('OSR');
        expect(html).toContain('L4');
        expect(html).not.toContain('46');

        expect(html).toContain('bg-compiler-c2/10 text-compiler-c2');
        expect(html).toContain('bg-compiler-c2-deep/10 text-compiler-c2-deep');
        expect(html).toContain('bg-level-4/10 text-level-4');
        expect(html).toContain('class="text-sig-method font-semibold"');
        expect(html).toContain('text-sig-package');
        expect(html).toContain('text-sig-class font-medium');
        expect(html).not.toContain('>Level 4<');
    });

    it('does not invent a no-arg signature when the parameter list is unknown', () => {
        const sparse: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-sparse',
                methodName: 'work',
                signature: 'example.Sample',
                returnTypeName: null,
                paramTypeNames: null,
            },
        };
        render(<CompilationTimelineView events={[sparse]}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('title="example.Sample.work"');
        expect(html).toContain('>example.</span>');
        expect(html).toContain('>Sample</span>');
        expect(html).not.toContain('work()');
        expect(html).toContain('>work</span>');
        expect(html).not.toContain('>(</span>');
        expect(html).not.toContain('>)</span>');
    });

    it('renders empty parentheses for a known-empty parameter list', () => {
        const noArgs: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-no-args',
                methodName: 'work',
                signature: 'example.Sample',
                returnTypeName: null,
                paramTypeNames: [],
            },
        };
        render(<CompilationTimelineView events={[noArgs]}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('title="example.Sample.work()"');
        expect(html).toContain('>(</span>');
        expect(html).toContain('>)</span>');
    });

    it('qualifies constructors and class-only members with the declaring class', () => {
        const constructorEvent: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-ctor',
                methodName: '<init>',
                signature: 'com.example.Worker',
                returnTypeName: null,
                paramTypeNames: ['int'],
            },
        };
        const classOnly: CompilationTimelineEvent = {
            ...event('NMETHOD', 6, '46'),
            method: {
                methodId: 'm-class-only',
                methodName: null,
                signature: 'example.Sample',
                returnTypeName: null,
                paramTypeNames: null,
            },
        };
        const events = [constructorEvent, classOnly];
        render(<CompilationTimelineView events={events}/>);

        const constructorHtml = formatTooltip(capturedOption(), 5);
        // Without the class both constructors would read `<init>(int)` alike.
        expect(constructorHtml).toContain('title="com.example.Worker.&lt;init&gt;(int)"');
        expect(constructorHtml).toContain('>com.example.</span>');
        expect(constructorHtml).toContain('>Worker</span>');
        expect(constructorHtml).toContain('&lt;init&gt;');
        expect(constructorHtml).not.toContain('>Sample</span>');

        const classOnlyHtml = formatTooltip(capturedOption(), 6);
        expect(classOnlyHtml).toContain('title="example.Sample"');
        expect(classOnlyHtml).toContain('>example.</span>');
        expect(classOnlyHtml).toContain('>Sample</span>');
    });

    it('shows no return type for constructors recorded with one', () => {
        // Timeline refs have no constructor flag; the <init> name is the marker,
        // so a stray return type must not leak into the title.
        const constructorEvent: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-ctor',
                methodName: '<init>',
                signature: 'com.example.Worker',
                returnTypeName: 'void',
                paramTypeNames: ['int'],
            },
        };
        render(<CompilationTimelineView events={[constructorEvent]}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('title="com.example.Worker.&lt;init&gt;(int)"');
        expect(html).not.toContain('void');
    });

    it('omits the method block when neither member name nor declaring class was recorded', () => {
        const fragmentsOnly: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-fragments',
                methodName: null,
                signature: null,
                returnTypeName: 'int',
                paramTypeNames: ['long'],
            },
        };
        render(<CompilationTimelineView events={[fragmentsOnly]}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).not.toContain('title="int');
        expect(html).not.toContain('>(long)</span>');
    });

    it('omits absent optional tooltip metadata instead of rendering placeholders', () => {
        render(<CompilationTimelineView events={[event('QUEUE', 60, '')]}/>);

        const html = formatTooltip(capturedOption(), 60);

        expect(html).toContain('Event 1');
        expect(html).toContain('QUEUE');
        expect(html).not.toContain('Compile ID');
        expect(html).not.toContain('null');
        expect(html).not.toContain('undefined');
        expect(html).not.toContain('N/A');
    });

    it('escapes dynamic tooltip text before inserting it into HTML', () => {
        const hostile: CompilationTimelineEvent = {
            ...event('NMETHOD', 5, '<script>alert(1)</script>'),
            method: {
                methodId: 'm-hostile',
                methodName: '<img src=x onerror="alert(1)">',
                signature: null,
                returnTypeName: null,
                paramTypeNames: null,
            },
        };
        render(<CompilationTimelineView events={[hostile]}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).not.toContain('<script>');
        expect(html).not.toContain('<img');
        expect(html).toContain('&lt;img src=x onerror=');
        expect(html).toContain('Compile ID: &lt;script&gt;alert(1)&lt;/script&gt;');
    });

    it('shows a recorded-empty state for an empty session', () => {
        render(<CompilationTimelineView events={[]}/>);

        expect(screen.getByText('No compilation events recorded for this session.')).toBeTruthy();
        expect(chart.setOption).not.toHaveBeenCalled();
    });
});
