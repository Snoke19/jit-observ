import {cleanup, render} from '@testing-library/react';
import type {EChartsOption} from 'echarts';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {HistogramChart} from '@/features/workbench/histogram/HistogramChart.tsx';

const chart = vi.hoisted(() => ({
    setOption: vi.fn(),
    resize: vi.fn(),
    dispose: vi.fn(),
}));

vi.mock('echarts/core', () => ({
    init: () => chart,
    use: vi.fn(),
}));

function capturedOption(): EChartsOption {
    const option = chart.setOption.mock.calls.at(-1)?.[0] as EChartsOption | undefined;
    if (!option) throw new Error('expected the chart to receive an option');
    return option;
}

function onlySeries(option: EChartsOption) {
    return (Array.isArray(option.series) ? option.series[0] : option.series) as {
        type?: unknown;
        data?: unknown;
        barWidth?: unknown;
    };
}

afterEach(() => {
    cleanup();
    chart.setOption.mockClear();
    chart.resize.mockClear();
    chart.dispose.mockClear();
});

describe('HistogramChart', () => {
    it('plots exact metric values on a numeric value axis without losing gaps', () => {
        const points = [
            {value: 1, count: 2},
            {value: 2, count: 1},
            {value: 7, count: 3},
            {value: 12, count: 1},
            {value: 15, count: 1},
        ];

        render(<HistogramChart data={points} histogramType="compilation-times"/>);

        const option = capturedOption();
        const xAxis = option.xAxis as {
            type?: unknown;
            axisLabel?: { formatter?: (value: number) => string };
        };
        const tooltip = option.tooltip as { formatter?: (params: unknown) => string };
        const series = onlySeries(option);

        expect(xAxis.type).toBe('value');
        expect(xAxis.axisLabel?.formatter?.(7)).toBe('7 ms');
        expect(series.type).toBe('bar');
        expect(typeof series.barWidth).toBe('number');
        expect(series.data).toEqual([
            [1, 2],
            [2, 1],
            [7, 3],
            [12, 1],
            [15, 1],
        ]);
        expect(tooltip.formatter?.({value: [7, 3]})).toBe('7 ms: 3');
    });

    it('formats byte-size axes and tooltips with the selected metric', () => {
        render(<HistogramChart data={[{value: 2048, count: 2}]} histogramType="nativecode-size"/>);

        const option = capturedOption();
        const xAxis = option.xAxis as { axisLabel?: { formatter?: (value: number) => string } };
        const tooltip = option.tooltip as { formatter?: (params: unknown) => string };

        expect(xAxis.axisLabel?.formatter?.(2048)).toBe('2.0 KB');
        expect(tooltip.formatter?.({value: [2048, 2]})).toBe('2.0 KB: 2');
        expect(onlySeries(option).data).toEqual([[2048, 2]]);
    });
});
