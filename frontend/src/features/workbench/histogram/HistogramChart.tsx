import type {EChartsType} from 'echarts/core';
import {init, use as registerComponents} from 'echarts/core';
import {CustomChart} from 'echarts/charts';
import {DataZoomComponent, GridComponent, TooltipComponent} from 'echarts/components';
import {SVGRenderer} from 'echarts/renderers';
import type {EChartsOption} from 'echarts';
import {useEffect, useMemo, useRef, useState} from 'react';
import {chartTheme} from '@/lib/chart-theme.ts';
import {
    CHART_GRID,
    chartAxisLabelStyle,
    chartBaseOption,
    chartDataZoomOptions,
    chartSplitLineStyle,
    chartTooltipStyle,
} from '@/lib/chart-style.ts';
import {formatBytes, formatCount, formatSeconds} from '@/lib/format.ts';
import type {HistogramPoint} from '@/lib/api/types.ts';
import type {HistogramType} from '@/lib/api/histograms.ts';

registerComponents([GridComponent, TooltipComponent, DataZoomComponent, CustomChart, SVGRenderer]);

type HistogramChartProps = {
    data: readonly HistogramPoint[];
    histogramType: HistogramType;
};

const AXIS_CONFIG: Record<HistogramType, {
    xAxisName: string;
    xFormatter: (v: number) => string;
    yAxisName: string;
    seriesName: string
}> = {
    'compilation-times': {
        xAxisName: 'Duration (seconds)',
        xFormatter: (v: number) => formatSeconds(v),
        yAxisName: 'Compilations',
        seriesName: 'Compilation count',
    },
    'bytecode-size': {
        xAxisName: 'Bytecode size (bytes)',
        xFormatter: (v: number) => formatBytes(v),
        yAxisName: 'Methods',
        seriesName: 'Method count',
    },
    'nativecode-size': {
        xAxisName: 'Native size (bytes)',
        xFormatter: (v: number) => formatBytes(v),
        yAxisName: 'Compilations',
        seriesName: 'Compilation count',
    },
};

export function HistogramChart({data, histogramType}: HistogramChartProps) {
    const elementRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<EChartsType | null>(null);
    const [themeRevision, setThemeRevision] = useState(0);

    useEffect(() => {
        const observer = new MutationObserver(() => setThemeRevision(revision => revision + 1));
        observer.observe(document.documentElement, {attributes: true, attributeFilter: ['class']});
        return () => observer.disconnect();
    }, []);

    // Smallest gap between consecutive distinct values = the real bucket granularity.
    const binWidth = useMemo(() => {
        let min = Infinity;
        for (let i = 1; i < data.length; i++) {
            const gap = data[i].value - data[i - 1].value;
            if (gap > 0 && gap < min) min = gap;
        }
        return Number.isFinite(min) ? min : 1;
    }, [data]);

    const option = useMemo<EChartsOption>(() => {
        void themeRevision;
        const theme = chartTheme();
        const config = AXIS_CONFIG[histogramType];

        const bars = data.map(point => [point.value, point.count] as [number, number]);

        return {
            ...chartBaseOption(theme),
            grid: {...CHART_GRID, bottom: 110},
            tooltip: {
                ...chartTooltipStyle(theme),
                trigger: 'item',
                confine: true,
                extraCssText: 'max-width: min(420px, calc(100vw - 32px)); overflow-wrap: anywhere; white-space: normal; box-shadow: none;',
                formatter: (params: unknown) => {
                    if (!params || typeof params !== 'object' || Array.isArray(params)) return '';
                    const value = (params as { value?: unknown }).value;
                    if (!Array.isArray(value) || value.length < 2) return '';
                    const metricValue = Number(value[0]);
                    const count = Number(value[1]);
                    if (!Number.isFinite(metricValue) || !Number.isFinite(count)) return '';
                    return `${config.xFormatter(metricValue)}: ${formatCount(count)}`;
                },
            },
            xAxis: {
                type: 'value',
                name: config.xAxisName,
                nameLocation: 'middle',
                nameGap: 48,
                nameTextStyle: {color: theme.muted, fontSize: 11},
                min: (value: { min: number }) => value.min - binWidth / 2,
                max: (value: { max: number }) => value.max + binWidth / 2,
                splitLine: chartSplitLineStyle(theme),
                axisLabel: {
                    ...chartAxisLabelStyle(theme, 12),
                    rotate: 45,
                    formatter: (value: number) => config.xFormatter(value),
                },
            },
            yAxis: {
                type: 'value',
                name: config.yAxisName,
                nameLocation: 'middle',
                nameGap: 48,
                nameRotate: 90,
                nameTextStyle: {color: theme.muted, fontSize: 11},
                min: 0,
                splitLine: chartSplitLineStyle(theme),
                axisLabel: {
                    ...chartAxisLabelStyle(theme, 12),
                    formatter: (value: number) => formatCount(value),
                },
            },
            dataZoom: chartDataZoomOptions(theme, {
                height: 20,
                bottom: 36,
                showDetail: false,
                selectedDataBackground: true,
            }),
            series: [{
                name: config.seriesName,
                type: 'custom',
                clip: true,
                renderItem: (_params, api) => {
                    const value = api.value(0) as number;
                    const count = api.value(1) as number;

                    const pxBinWidth = (api.size!([binWidth, 0]) as number[])[0];
                    const barWidth = Math.max(pxBinWidth * 0.85, 1); // 15% gap between bars

                    const top = api.coord([value, count]);
                    const bottom = api.coord([value, 0]);

                    return {
                        type: 'rect',
                        shape: {
                            x: top[0] - barWidth / 2,
                            y: top[1],
                            width: barWidth,
                            height: bottom[1] - top[1],
                        },
                        style: api.style(),
                    };
                },
                encode: {x: 0, y: 1},
                data: bars,
            }],
        };
    }, [data, histogramType, themeRevision, binWidth]);

    useEffect(() => {
        const element = elementRef.current;
        if (!element) return;

        const chart = init(element, undefined, {renderer: 'svg'});
        chartRef.current = chart;

        const resizeObserver = typeof ResizeObserver === 'undefined'
            ? null
            : new ResizeObserver(() => chart.resize());
        resizeObserver?.observe(element);

        return () => {
            resizeObserver?.disconnect();
            chart.dispose();
            chartRef.current = null;
        };
    }, []);

    useEffect(() => {
        chartRef.current?.setOption(option);
    }, [option]);

    return (
        <div ref={elementRef} role="img" aria-label="Histogram chart"
             className="h-150 min-h-0 w-full rounded-xl bg-card"/>
    );
}
