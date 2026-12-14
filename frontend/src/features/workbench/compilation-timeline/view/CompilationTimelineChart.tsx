import {LineChart} from 'echarts/charts';
import {GridComponent, TooltipComponent} from 'echarts/components';
import type {EChartsType} from 'echarts/core';
import {init, use as registerComponents} from 'echarts/core';
import {SVGRenderer} from 'echarts/renderers';
import {useEffect, useMemo, useRef} from 'react';
import type {EChartsOption} from 'echarts';
import {chartTheme} from '@/lib/chart-theme.ts';
import {formatCount, formatSeconds} from '@/lib/format.ts';
import type {TimelinePoint} from '../model/timeline.ts';

registerComponents([LineChart, GridComponent, TooltipComponent, SVGRenderer]);

const SYMBOL_LIMIT = 80;
const LARGE_DATASET_THRESHOLD = 2000;

export function CompilationTimelineChart({points}: { points: readonly TimelinePoint[] }) {
    const elementRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<EChartsType | null>(null);

    const option = useMemo<EChartsOption>(() => {
        const theme = chartTheme();
        const isLargeDataset = points.length > LARGE_DATASET_THRESHOLD;

        const lastPoint = points.at(-1);
        const maxData = lastPoint?.index ?? 0;

        return {
            animation: true,
            animationDuration: 450,
            animationEasing: 'cubicOut',
            color: theme.line ? [theme.line] : undefined,
            textStyle: {fontFamily: theme.fontFamily},

            grid: {
                left: 0,
                right: 20,
                top: 20,
                bottom: 60
            },

            tooltip: {
                trigger: 'axis',
                confine: true,
                backgroundColor: theme.surface,
                borderColor: theme.border,
                borderWidth: 1,
                padding: [8, 12],
                textStyle: {color: theme.text, fontFamily: theme.fontFamily, fontSize: 12},
                axisPointer: {type: 'line', lineStyle: {color: theme.border, type: 'dashed', width: 1}},
                formatter: params => {
                    const [item] = Array.isArray(params) ? params : [params];
                    const [timestamp, index] = item.value as [number, number];
                    return `<div style="font-weight:600">${formatSeconds(timestamp)}</div>`
                        + `<div style="color:${theme.muted ?? 'inherit'}">Event ${formatCount(index)}</div>`;
                },
            },

            xAxis: {
                type: 'value',
                name: 'JVM uptime',
                nameLocation: 'middle',
                nameTextStyle: {color: theme.muted, fontSize: 10},
                max: 'dataMax',
                splitLine: {lineStyle: {color: theme.border, type: 'dashed'}},
                axisLabel: {
                    color: theme.muted,
                    fontSize: 11,
                    hideOverlap: true,
                    margin: 12,
                    formatter: (value: number) => formatSeconds(value),
                },
            },

            yAxis: {
                type: 'value',
                name: 'Compilation events',
                nameLocation: 'center',
                nameTextStyle: {color: theme.muted, fontSize: 10},
                max: maxData + 35,
                minInterval: 1,
                splitLine: {lineStyle: {color: theme.border, type: 'dashed'}},
                axisLabel: {
                    color: theme.muted,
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
                    data: points.map(point => [point.timestamp, point.index]),
                    showSymbol: points.length <= SYMBOL_LIMIT,
                    symbol: 'circle',
                    symbolSize: 5,
                    itemStyle: {borderColor: theme.surface, borderWidth: 1},
                    lineStyle: {width: 2},
                    emphasis: {scale: 1.8},
                    large: isLargeDataset,
                    sampling: isLargeDataset ? 'lttb' : undefined,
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
        <div ref={elementRef}
             role="img"
             className="h-150 min-h-0 w-full rounded-xl bg-card"/>
    );
}