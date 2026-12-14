import {LineChart} from 'echarts/charts';
import {DataZoomComponent, GridComponent, TooltipComponent} from 'echarts/components';
import type {EChartsType} from 'echarts/core';
import {init, use as registerComponents} from 'echarts/core';
import {SVGRenderer} from 'echarts/renderers';
import type {EChartsOption} from 'echarts';
import {useEffect, useMemo, useRef} from 'react';
import {chartTheme} from '@/lib/chart-theme.ts';
import {formatCount, formatSeconds} from '@/lib/format.ts';
import type {TimelinePoint} from '../model/timeline.ts';

registerComponents([LineChart, GridComponent, TooltipComponent, SVGRenderer, DataZoomComponent]);

const SYMBOL_LIMIT = 80;
const LARGE_DATASET_THRESHOLD = 2000;
const MAX_TOOLTIP_EVENTS = 10;

export function CompilationTimelineChart({points}: { points: readonly TimelinePoint[] }) {
    const elementRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<EChartsType | null>(null);

    const option = useMemo<EChartsOption>(() => {
        const theme = chartTheme();
        const isLargeDataset = points.length > LARGE_DATASET_THRESHOLD;

        const lineColor = theme.line;
        const borderColor = theme.border;
        const mutedColor = theme.muted;
        const surfaceColor = theme.surface;
        const textColor = theme.text;

        const lastPoint = points.at(-1);
        const maxIndex = lastPoint?.index ?? 0;
        const yAxisMax = maxIndex + Math.max(2, Math.ceil(maxIndex * 0.05));

        const pointsByTimestamp = new Map<number, TimelinePoint[]>();
        for (const point of points) {
            const atTimestamp = pointsByTimestamp.get(point.timestamp);
            if (atTimestamp) {
                atTimestamp.push(point);
            } else {
                pointsByTimestamp.set(point.timestamp, [point]);
            }
        }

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
                trigger: 'axis',
                confine: true,
                backgroundColor: surfaceColor, borderColor,
                borderWidth: 1,
                padding: [8, 12],
                textStyle: {color: textColor, fontFamily: theme.fontFamily, fontSize: 12},
                axisPointer: {
                    type: 'line',
                    lineStyle: {color: borderColor, type: 'dashed', width: 1},
                },
                formatter: params => {
                    const items = Array.isArray(params) ? params : [params];
                    const first = items[0];
                    if (!first) return '';

                    const value = first.value;
                    if (!Array.isArray(value) || value.length < 2) return '';

                    const x = value[0];
                    if (typeof x !== 'number' || !Number.isFinite(x)) return '';

                    const eventsAtTime = pointsByTimestamp.get(x) ?? [];
                    if (eventsAtTime.length === 0) return '';

                    const listed = eventsAtTime.slice(0, MAX_TOOLTIP_EVENTS);
                    const overflow = eventsAtTime.length - listed.length;

                    const header = `<div style="font-weight:600;margin-bottom:2px">${formatSeconds(x)}</div>`;
                    const summary = eventsAtTime.length > 1
                        ? `<div style="color:${mutedColor};font-size:11px;margin-bottom:2px">` +
                        `${formatCount(eventsAtTime.length)} events at this time</div>`
                        : '';
                    const rows = listed
                        .map(point =>
                            `<div style="color:${mutedColor}">Event ${formatCount(point.index)}</div>`,
                        )
                        .join('');
                    const more = overflow > 0
                        ? `<div style="color:${mutedColor}">…and ${formatCount(overflow)} more</div>`
                        : '';

                    return header + summary + rows + more;
                },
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
                    name: 'JIT events',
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
                    large: isLargeDataset,
                    sampling: isLargeDataset ? 'lttb' : undefined,
                },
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
    }, [points]);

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
        <div ref={elementRef} role="img" className="h-150 min-h-0 w-full rounded-xl bg-card"/>
    );
}