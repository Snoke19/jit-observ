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
