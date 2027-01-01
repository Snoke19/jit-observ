import {cleanup, render, screen} from '@testing-library/react';
import type {EChartsOption} from 'echarts';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import CodeCacheView from '@/features/workbench/codecache/CodeCacheView.tsx';
import {CodeCacheChart} from '@/features/workbench/codecache/CodeCacheChart.tsx';
import {codeCacheEventStyle} from '@/lib/colors/code-cache-event-colors.ts';
import type {CodeCacheEventInfo} from '@/lib/api/types.ts';
import {toSrgb} from '@/lib/charts/chart-theme.ts';
import {formatBytes, formatMillis} from '@/lib/format.ts';

const chart = vi.hoisted(() => ({
    setOption: vi.fn(),
    resize: vi.fn(),
    dispose: vi.fn(),
}));

vi.mock('echarts/core', () => ({
    init: () => chart,
    use: vi.fn(),
}));

const EVENTS: CodeCacheEventInfo[] = [
    {type: 'COMPILATION', timestampMillis: 1985, freeCodeCacheBytes: 616000},
    {type: 'SWEEPER', timestampMillis: 90000, freeCodeCacheBytes: 2048},
    {type: 'CACHE_FULL', timestampMillis: 3600000, freeCodeCacheBytes: 0},
];

const TOKEN_VALUES: Record<CodeCacheEventInfo['type'], string> = {
    COMPILATION: 'oklch(0.48 0.08 250)',
    SWEEPER: 'oklch(0.50 0.08 175)',
    CACHE_FULL: 'oklch(0.50 0.16 25)',
};

function capturedOption(): EChartsOption {
    const option = chart.setOption.mock.calls.at(-1)?.[0] as EChartsOption | undefined;
    if (!option) throw new Error('expected the chart to receive an option');
    return option;
}

function tooltipFormatter(option: EChartsOption): (params: unknown) => string {
    const tooltip = option.tooltip as { formatter?: (params: unknown) => string } | undefined;
    if (!tooltip?.formatter) throw new Error('expected a tooltip formatter');
    return tooltip.formatter;
}

function renderView(events: CodeCacheEventInfo[]) {
    const router = createMemoryRouter([
        {path: '/', loader: () => ({data: events}), element: <CodeCacheView/>},
    ]);
    render(<RouterProvider router={router}/>);
}

afterEach(() => {
    cleanup();
    chart.setOption.mockClear();
    chart.resize.mockClear();
    chart.dispose.mockClear();
    vi.unstubAllGlobals();
});

describe('CodeCacheChart', () => {
    it('formats tooltips for all event types with mapped labels, colors and formatted values', () => {
        const root = document.documentElement;
        for (const [type, value] of Object.entries(TOKEN_VALUES)) {
            root.style.setProperty(codeCacheEventStyle(type as CodeCacheEventInfo['type']).token, value);
        }
        try {
            render(<CodeCacheChart data={EVENTS}/>);

            const format = tooltipFormatter(capturedOption());
            for (const event of EVENTS) {
                const style = codeCacheEventStyle(event.type);
                const output = format({
                    data: {
                        value: [event.timestampMillis, event.freeCodeCacheBytes],
                        type: event.type
                    },
                });

                expect(output).toContain(style.label);
                expect(output).toContain(event.type);
                expect(output).toContain(formatMillis(event.timestampMillis));
                expect(output).toContain(formatBytes(event.freeCodeCacheBytes));
                expect(output).toContain(toSrgb(TOKEN_VALUES[event.type]));
                expect(output).not.toContain('Native code size');
            }
        } finally {
            for (const type of Object.keys(TOKEN_VALUES) as CodeCacheEventInfo['type'][]) {
                root.style.removeProperty(codeCacheEventStyle(type).token);
            }
        }
    });

    it('returns an empty tooltip for invalid or unexpected formatter input', () => {
        render(<CodeCacheChart data={EVENTS}/>);
        const format = tooltipFormatter(capturedOption());

        expect(format(undefined)).toBe('');
        expect(format([])).toBe('');
        expect(format({})).toBe('');
        expect(format({data: [1, 2]})).toBe('');
        expect(format({data: {value: [Number.NaN, 1], type: 'COMPILATION'}})).toBe('');
        expect(format({data: {value: [1, 2], type: 'UNKNOWN'}})).toBe('');
    });

    it('keeps one connected series with event marker shapes and sizes', () => {
        render(<CodeCacheChart data={EVENTS}/>);

        const series = (capturedOption().series as Array<{
            data?: unknown;
            symbol?: (value: number | number[], params: unknown) => string;
            symbolSize?: (value: number | number[], params: unknown) => number;
        }>)[0];
        expect(series.data).toEqual(EVENTS.map(event => ({
            value: [event.timestampMillis, event.freeCodeCacheBytes],
            type: event.type
        })));

        const params = (type: CodeCacheEventInfo['type']) => ({data: {value: [1, 2], type}});
        expect(series.symbol?.(0, params('COMPILATION'))).toBe('circle');
        expect(series.symbol?.(0, params('SWEEPER'))).toBe('diamond');
        expect(series.symbol?.(0, params('CACHE_FULL'))).toBe('triangle');
        expect(series.symbolSize?.(0, params('COMPILATION'))).toBe(7);
        expect(series.symbolSize?.(0, params('SWEEPER'))).toBe(10);
        expect(series.symbolSize?.(0, params('CACHE_FULL'))).toBe(10);
    });

    it('keeps the item tooltip independent from a snapped vertical axis pointer', () => {
        render(<CodeCacheChart data={EVENTS}/>);

        const option = capturedOption();
        const tooltip = option.tooltip as { trigger?: string };
        const xAxis = option.xAxis as {
            axisPointer?: {
                show?: boolean;
                type?: string;
                snap?: boolean;
                triggerTooltip?: boolean;
                label?: { show?: boolean }
            };
        };
        expect(tooltip.trigger).toBe('item');
        expect(xAxis.axisPointer).toMatchObject({
            show: true,
            type: 'line',
            snap: true,
            triggerTooltip: false,
            label: {show: false},
        });
    });

    it('formats events sharing a timestamp individually', () => {
        render(<CodeCacheChart data={EVENTS}/>);
        const format = tooltipFormatter(capturedOption());

        const sweeper = format({data: {value: [90, 2048], type: 'SWEEPER'}});
        const full = format({data: {value: [90, 0], type: 'CACHE_FULL'}});
        expect(sweeper).toContain('Sweep');
        expect(sweeper).not.toContain('Code Cache Full');
        expect(full).toContain('Code Cache Full');
        expect(full).not.toContain('Sweep');
    });

    it('keeps tooltips limited to the event timestamp and free code cache', () => {
        render(<CodeCacheChart data={EVENTS}/>);
        const format = tooltipFormatter(capturedOption());

        const compilation = format({
            data: {value: [1985, 616000], type: 'COMPILATION'},
        });
        expect(compilation).toContain('Compilation');
        expect(compilation).toContain(formatMillis(1985));
        expect(compilation).toContain(formatBytes(616000));
        expect(compilation).not.toContain('Native code size');
    });
});

describe('CodeCacheView', () => {
    it('describes all code cache event types', async () => {
        renderView(EVENTS);

        expect(await screen.findByText(
            'Free code cache capacity over JVM uptime, including compilation, sweeper, and cache-full events.',
        )).toBeTruthy();
    });

    it('shows the chart when only non-compilation events exist', async () => {
        renderView(EVENTS.filter(event => event.type !== 'COMPILATION'));

        expect(await screen.findByRole('img', {name: 'Free code cache over JVM uptime'})).toBeTruthy();
        expect(screen.queryByText('No code cache measurements available for this session.')).toBeNull();
    });

    it('shows the empty state only when there are no events at all', async () => {
        renderView([]);

        expect(await screen.findByText('No code cache measurements available for this session.')).toBeTruthy();
        expect(screen.queryByRole('img', {name: 'Free code cache over JVM uptime'})).toBeNull();
    });
});
