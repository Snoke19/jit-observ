import {LineChart, ScatterChart} from 'echarts/charts';
import {DataZoomComponent, GridComponent, TooltipComponent} from 'echarts/components';
import type {EChartsType} from 'echarts/core';
import {init, use as registerComponents} from 'echarts/core';
import {SVGRenderer} from 'echarts/renderers';
import type {EChartsOption} from 'echarts';
import {useEffect, useMemo, useRef, useState} from 'react';
import {chartTheme} from '@/lib/chart-theme.ts';
import {
    CHART_GRID,
    CHART_SYMBOL,
    chartAxisLabelStyle,
    chartBaseOption,
    chartDataZoomOptions,
    chartGlobalLineSeriesStyle,
    chartPaintColor,
    chartPointStyle,
    chartSelectedItemStyle,
    chartSplitLineStyle,
    chartTooltipStyle,
} from '@/lib/chart-style.ts';
import {timelineEventPointColor} from '@/lib/timeline-colors.ts';
import {formatCount, formatSeconds} from '@/lib/format.ts';
import type {TimelinePoint} from '../model/timeline.ts';
import {
    compilationTimelineTooltipHtml
} from "@/features/workbench/compilation-timeline/view/CompilationTimelineChartTooltip.ts";

registerComponents([LineChart, ScatterChart, GridComponent, TooltipComponent, SVGRenderer, DataZoomComponent]);

const GLOBAL_SERIES_NAME = 'JIT events';
const SELECTED_SERIES_NAME = 'Selected method';
const SELECTED_SERIES_ID = 'selected-method-scatter';

function isTimelinePoint(value: unknown): value is TimelinePoint {
    if (!value || typeof value !== 'object') return false;

    const point = value as { timestamp?: unknown; index?: unknown; event?: unknown };

    return typeof point.timestamp === 'number'
        && typeof point.index === 'number'
        && !!point.event
        && typeof point.event === 'object';
}

type CompilationTimelineChartProps = {
    points: readonly TimelinePoint[];
    selectedMethodId?: string | null;
}

export function CompilationTimelineChart({points, selectedMethodId}: CompilationTimelineChartProps) {
    const elementRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<EChartsType | null>(null);
    const [themeRevision, setThemeRevision] = useState(0);

    useEffect(() => {
        const observer = new MutationObserver(() => setThemeRevision(revision => revision + 1));
        observer.observe(document.documentElement, {attributes: true, attributeFilter: ['class']});
        return () => observer.disconnect();
    }, []);

    const option = useMemo<EChartsOption>(() => {
        void themeRevision;
        const theme = chartTheme();

        const lineColor = theme.line;
        const mutedColor = theme.muted;

        const lastPoint = points.at(-1);
        const maxIndex = lastPoint?.index ?? 0;
        const yAxisMax = maxIndex + Math.max(2, Math.ceil(maxIndex * 0.05));

        const selectedPoints = selectedMethodId ?
            points.filter(point => point.event.method?.methodId === selectedMethodId) : [];

        const pointStyle = (point: TimelinePoint) => {
            const paint = timelineEventPointColor(point.event);
            const color = chartPaintColor(theme, paint) ?? lineColor;
            return chartPointStyle(theme, color, Boolean(paint.outline));
        };

        const resolveSelectedPoint = (params: unknown): TimelinePoint | undefined => {
            if (!params || typeof params !== 'object' || Array.isArray(params)) return undefined;

            const param = params as { seriesName?: unknown; data?: { point?: unknown } };
            if (param.seriesName !== SELECTED_SERIES_NAME) return undefined;

            return isTimelinePoint(param.data?.point) ? param.data.point : undefined;
        };

        const formatSelectedTooltip = (params: unknown): string => {
            const point = resolveSelectedPoint(params);
            if (!point || !selectedMethodId || point.event.method?.methodId !== selectedMethodId) return '';
            return compilationTimelineTooltipHtml(point.timestamp, [point], mutedColor);
        };

        return {
            ...chartBaseOption(theme),

            grid: {...CHART_GRID},

            tooltip: {
                ...chartTooltipStyle(theme),
                formatter: formatSelectedTooltip,
            },

            xAxis: {
                type: 'value',
                splitNumber: 10,
                name: 'JVM uptime',
                nameLocation: 'middle',
                nameGap: 32,
                nameTextStyle: {color: mutedColor, fontSize: 11},
                max: 'dataMax',
                splitLine: {show: false},
                axisLabel: {
                    ...chartAxisLabelStyle(theme, 12),
                    formatter: (value: number) => formatSeconds(value),
                },
            },

            yAxis: {
                type: 'value',
                splitNumber: 10,
                name: 'Compilation events',
                nameLocation: 'middle',
                nameGap: 48,
                nameRotate: 90,
                nameTextStyle: {color: mutedColor, fontSize: 11},
                min: 0,
                max: yAxisMax,
                minInterval: 1,
                splitLine: chartSplitLineStyle(theme),
                axisLabel: {
                    ...chartAxisLabelStyle(theme, 12),
                    formatter: (value: number) => formatCount(Math.round(value)),
                },
            },

            series: [
                {
                    name: GLOBAL_SERIES_NAME,
                    type: 'line',
                    step: 'end',
                    data: points.map(point => [point.timestamp, point.index]),
                    showSymbol: points.length <= CHART_SYMBOL.showLimit,
                    symbol: 'circle',
                    symbolSize: CHART_SYMBOL.size,
                    ...chartGlobalLineSeriesStyle(theme),
                    connectNulls: false,
                    sampling: 'none',
                    tooltip: {show: false},
                },
                ...(selectedMethodId ? [{
                    id: SELECTED_SERIES_ID,
                    name: SELECTED_SERIES_NAME,
                    type: 'scatter' as const,
                    data: selectedPoints.map(point => ({
                        value: [point.timestamp, point.index] as [number, number],
                        point,
                        itemStyle: pointStyle(point),
                    })),
                    symbol: 'circle',
                    symbolSize: CHART_SYMBOL.selectedSize,
                    itemStyle: chartSelectedItemStyle(theme),
                    emphasis: {scale: CHART_SYMBOL.selectedEmphasisScale},
                    tooltip: {
                        trigger: 'item' as const,
                        formatter: formatSelectedTooltip,
                    },
                    z: 10,
                }] : []),
            ],

            dataZoom: chartDataZoomOptions(theme, {
                height: 32,
                bottom: 20,
                selectedDataBackground: true,
            }),
        };
    }, [points, selectedMethodId, themeRevision]);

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
        chartRef.current?.setOption(option, {replaceMerge: ['series']});
    }, [option]);

    return (
        <div ref={elementRef} role="img" aria-label="Compilation timeline chart"
             className="h-150 min-h-0 w-full rounded-xl bg-card"/>
    );
}