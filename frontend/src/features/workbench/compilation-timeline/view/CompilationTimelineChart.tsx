import {LineChart, ScatterChart} from 'echarts/charts';
import {DataZoomComponent, GridComponent, TooltipComponent} from 'echarts/components';
import type {EChartsType} from 'echarts/core';
import {init, use as registerComponents} from 'echarts/core';
import {SVGRenderer} from 'echarts/renderers';
import type {EChartsOption} from 'echarts';
import {useEffect, useMemo, useRef} from 'react';
import {chartTheme} from '@/lib/chart-theme.ts';
import {formatCount, formatSeconds} from '@/lib/format.ts';
import type {TimelinePoint} from '../model/timeline.ts';
import {
    compilationTimelineTooltipHtml
} from "@/features/workbench/compilation-timeline/view/compilation-timeline-tooltip.ts";

registerComponents([LineChart, ScatterChart, GridComponent, TooltipComponent, SVGRenderer, DataZoomComponent]);

const SYMBOL_LIMIT = 80;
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

function pointFromDataItem(data: unknown): TimelinePoint | undefined {
    if (isTimelinePoint(data)) return data;
    if (!data || typeof data !== 'object') return undefined;
    const item = data as { point?: unknown; timelinePoint?: unknown; raw?: unknown };
    if (isTimelinePoint(item.point)) return item.point;
    if (isTimelinePoint(item.timelinePoint)) return item.timelinePoint;
    if (isTimelinePoint(item.raw)) return item.raw;
    return undefined;
}

type CompilationTimelineChartProps = {
    points: readonly TimelinePoint[];
    selectedMethodId?: string | null;
}

export function CompilationTimelineChart({points, selectedMethodId}: CompilationTimelineChartProps) {
    const elementRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<EChartsType | null>(null);

    const option = useMemo<EChartsOption>(() => {
        const theme = chartTheme();

        const lineColor = theme.line;
        const borderColor = theme.border;
        const mutedColor = theme.muted;
        const surfaceColor = theme.surface;
        const textColor = theme.text;

        const lastPoint = points.at(-1);
        const maxIndex = lastPoint?.index ?? 0;
        const yAxisMax = maxIndex + Math.max(2, Math.ceil(maxIndex * 0.05));

        const selectedPoints = selectedMethodId ?
            points.filter(point => point.event.method?.methodId === selectedMethodId) : [];

        const resolveSelectedPoint = (params: unknown): TimelinePoint | undefined => {
            const candidates = Array.isArray(params) ? params : [params];
            for (const candidate of candidates) {
                if (!candidate || typeof candidate !== 'object') continue;

                const param = candidate as {
                    seriesName?: unknown;
                    dataIndex?: unknown;
                    data?: unknown;
                };

                if (param.seriesName !== SELECTED_SERIES_NAME) continue;

                const carried = pointFromDataItem(param.data);
                if (carried) {
                    return carried;
                }

                if (typeof param.dataIndex === 'number' && Number.isInteger(param.dataIndex)) {
                    const byIndex = selectedPoints[param.dataIndex];
                    if (byIndex) {
                        return byIndex;
                    }
                }
            }
            return undefined;
        };

        const formatSelectedTooltip = (params: unknown): string => {
            const point = resolveSelectedPoint(params);
            if (!point || !selectedMethodId || point.event.method?.methodId !== selectedMethodId) return '';
            return compilationTimelineTooltipHtml(point.timestamp, [point], mutedColor);
        };

        return {
            animation: true,
            animationDuration: 450,
            animationEasing: 'cubicOut',
            color: lineColor ? [lineColor] : undefined,
            textStyle: {fontFamily: theme.fontFamily},

            grid: {
                containLabel: true,
                left: 15,
                right: 25,
                top: 16,
                bottom: 90
            },

            tooltip: {
                trigger: 'item',
                confine: true,
                extraCssText: 'max-width: min(420px, calc(100vw - 32px)); overflow-wrap: anywhere; white-space: normal;',
                backgroundColor: surfaceColor,
                borderColor,
                borderWidth: 1,
                padding: [8, 12],
                textStyle: {color: textColor, fontFamily: theme.fontFamily, fontSize: 12},
                formatter: formatSelectedTooltip,
            },

            xAxis: {
                type: 'value',
                name: 'JVM uptime',
                nameLocation: 'middle',
                nameGap: 32,
                nameTextStyle: {color: mutedColor, fontSize: 11},
                max: 'dataMax',
                splitLine: {lineStyle: {color: borderColor, type: 'dashed'}},
                axisLabel: {
                    color: mutedColor,
                    fontSize: 11,
                    hideOverlap: true,
                    margin: 12,
                    formatter: (value: number) => formatSeconds(value),
                },
            },

            yAxis: {
                type: 'value',
                name: 'Compilation events',
                nameLocation: 'middle',
                nameGap: 48,
                nameRotate: 90,
                nameTextStyle: {color: mutedColor, fontSize: 11},
                min: 0,
                max: yAxisMax,
                minInterval: 1,
                splitLine: {lineStyle: {color: borderColor, type: 'dashed'}},
                axisLabel: {
                    color: mutedColor,
                    fontSize: 11,
                    hideOverlap: true,
                    margin: 12,
                    formatter: (value: number) => formatCount(Math.round(value)),
                },
            },

            series: [
                {
                    name: GLOBAL_SERIES_NAME,
                    type: 'line',
                    step: 'end',
                    data: points.map(point => [point.timestamp, point.index]),
                    showSymbol: points.length <= SYMBOL_LIMIT,
                    symbol: 'circle',
                    symbolSize: 5,
                    itemStyle: {
                        borderColor: surfaceColor,
                        borderWidth: 1,
                    },
                    lineStyle: {width: 2},
                    areaStyle: {opacity: 0.12},
                    emphasis: {scale: 1.8},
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
                    })),
                    symbol: 'circle',
                    symbolSize: 11,
                    itemStyle: {
                        color: theme.highlight ?? lineColor,
                        borderColor: surfaceColor,
                        borderWidth: 1.5,
                    },
                    emphasis: {scale: 1.3},
                    tooltip: {
                        trigger: 'item' as const,
                        formatter: formatSelectedTooltip,
                    },
                    z: 10,
                }] : []),
            ],

            dataZoom: [
                {
                    type: 'inside',
                    xAxisIndex: 0,
                    filterMode: 'none',
                    zoomOnMouseWheel: true,
                    moveOnMouseMove: true,
                    moveOnMouseWheel: false,
                },
                {
                    type: 'slider',
                    xAxisIndex: 0,
                    height: 32,
                    bottom: 20,
                    borderColor,
                    backgroundColor: 'transparent',
                    fillerColor: 'transparent',
                    handleStyle: {color: lineColor ?? borderColor},
                    moveHandleStyle: {color: borderColor},
                    textStyle: {color: mutedColor, fontSize: 10},
                    dataBackground: {
                        lineStyle: {color: borderColor, opacity: 0.6},
                        areaStyle: {color: borderColor, opacity: 0.15},
                    },
                    selectedDataBackground: {
                        lineStyle: {color: lineColor ?? borderColor, opacity: 0.8},
                        areaStyle: {color: lineColor ?? borderColor, opacity: 0.2},
                    },
                },
            ],
        };
    }, [points, selectedMethodId]);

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
        // replaceMerge removes the scatter series when the selection is cleared.
        chartRef.current?.setOption(option, {replaceMerge: ['series']});
    }, [option]);

    return (
        <div ref={elementRef} role="img" className="h-150 min-h-0 w-full rounded-xl bg-card"/>
    );
}