import {use as registerComponents} from 'echarts/core';
import {LineChart} from 'echarts/charts';
import {DataZoomComponent, GridComponent, TooltipComponent} from 'echarts/components';
import {SVGRenderer} from 'echarts/renderers';
import type {EChartsOption} from 'echarts';
import type {CallbackDataParams} from 'echarts/types/dist/shared';
import {useMemo} from 'react';
import {codeCacheEventStyle} from '@/lib/colors/code-cache-event-colors.ts';
import {chartTheme, type ChartTheme} from '@/lib/charts/chart-theme.ts';
import {
    CHART_GRID,
    chartAxisLabelStyle,
    chartBaseOption,
    chartDataZoomOptions,
    chartGlobalLineSeriesStyle,
    chartSplitLineStyle,
    chartTooltipStyle
} from '@/lib/charts/chart-style.ts';
import type {CodeCacheEventInfo} from '@/lib/api/types.ts';
import {useEchartsChart, useEchartsOption} from '@/lib/charts/useEchartsChart.ts';
import {formatBytes, formatSeconds} from '@/lib/format.ts';
import {attr, html} from '@/lib/safe-html.ts';

registerComponents([DataZoomComponent, GridComponent, TooltipComponent, LineChart, SVGRenderer]);

type CodeCacheChartProps = {
    data: readonly CodeCacheEventInfo[];
};

type CodeCacheChartEvent = {
    value: [number, number];
    type: CodeCacheEventInfo['type'];
};

function isCodeCacheChartEvent(data: unknown): data is CodeCacheChartEvent {
    if (typeof data !== 'object' || data === null || Array.isArray(data)) return false;
    if (!('type' in data) || !('value' in data)) return false;

    const {type, value} = data;
    return (type === 'COMPILATION' || type === 'SWEEPER' || type === 'CACHE_FULL')
        && Array.isArray(value)
        && value.length >= 2
        && typeof value[0] === 'number'
        && Number.isFinite(value[0])
        && typeof value[1] === 'number'
        && Number.isFinite(value[1]);
}

function codeCacheEventFromParams(params: unknown): CodeCacheChartEvent | undefined {
    if (!params || typeof params !== 'object' || Array.isArray(params)) return undefined;
    if (!('data' in params)) return undefined;
    return isCodeCacheChartEvent(params.data) ? params.data : undefined;
}

function codeCacheTooltipHtml(params: unknown, theme: ChartTheme): string {
    const event = codeCacheEventFromParams(params);
    if (!event) return '';

    const style = codeCacheEventStyle(event.type);
    const color = theme.token(style.token);
    const tint = theme.token(style.token, 0.1);
    const [timestampSeconds, freeCodeCacheBytes] = event.value;

    return html`
        <div class="mb-2.5 flex max-w-100 min-w-0 flex-col gap-1.5">
            <div class="flex items-baseline justify-between gap-3 text-[11px] leading-[1.4]">
                <span class="inline-flex h-4.5 items-center justify-center rounded-md px-1.5 text-[10px] 
                font-semibold leading-none tracking-[0.02em] whitespace-nowrap"
                      ${attr('style', color && tint && `color:${color};background-color:${tint}`)}
                      title="${style.title}">${style.label}</span>
                <span class="font-medium tracking-[0.02em] whitespace-nowrap tabular-nums"
                      ${attr('style', theme.muted && `color:${theme.muted}`)}>${event.type}</span>
            </div>
            <div class="flex items-baseline justify-between gap-3 text-[11px] leading-[1.4]">
                <span ${attr('style', theme.muted && `color:${theme.muted}`)}>JVM uptime</span>
                <span class="tabular-nums">${formatSeconds(timestampSeconds)}</span>
            </div>
            <div class="flex items-baseline justify-between gap-3 text-[11px] leading-[1.4]">
                <span ${attr('style', theme.muted && `color:${theme.muted}`)}>Free code cache</span>
                <span class="tabular-nums">${formatBytes(freeCodeCacheBytes)}</span>
            </div>
        </div>
    `.value;
}

export function CodeCacheChart({data}: CodeCacheChartProps) {
    const {elementRef, chartRef, themeRevision} = useEchartsChart();

    const option = useMemo<EChartsOption>(() => {
        void themeRevision;
        const theme = chartTheme();

        const events: CodeCacheChartEvent[] = data.map(event => ({
            value: [event.timestampSeconds, event.freeCodeCacheBytes],
            type: event.type,
        }));

        return {
            ...chartBaseOption(theme),
            grid: {...CHART_GRID},
            tooltip: {
                ...chartTooltipStyle(theme),
                formatter: (params: unknown) => codeCacheTooltipHtml(params, theme),
            },
            xAxis: {
                type: 'value',
                splitNumber: 10,
                name: 'JVM uptime',
                nameLocation: 'middle',
                nameGap: 32,
                nameTextStyle: {
                    color: theme.muted,
                    fontSize: 11
                },
                axisPointer: {
                    show: true,
                    type: 'line',
                    snap: true,
                    triggerTooltip: false,
                    label: {show: false},
                    ...chartSplitLineStyle(theme),
                },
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
                name: 'Free code cache',
                nameLocation: 'middle',
                nameGap: 58,
                nameRotate: 90,
                nameTextStyle: {
                    color: theme.muted,
                    fontSize: 11
                },
                min: 0,
                minInterval: 1,
                splitLine: chartSplitLineStyle(theme),
                axisLabel: {
                    ...chartAxisLabelStyle(theme, 12),
                    formatter: (value: number) => formatBytes(value),
                },
            },
            series: [
                {
                    name: 'Free Code Cache',
                    type: 'line',
                    data: events,
                    ...chartGlobalLineSeriesStyle(theme),
                    showSymbol: true,
                    symbol: (_value: number | number[], params: CallbackDataParams) => {
                        if (!isCodeCacheChartEvent(params.data)) return 'circle';
                        switch (params.data.type) {
                            case 'SWEEPER':
                                return 'diamond';
                            case 'CACHE_FULL':
                                return 'triangle';
                            default:
                                return 'circle';
                        }
                    },
                    symbolSize: (_value: number | number[], params: CallbackDataParams) => {
                        if (!isCodeCacheChartEvent(params.data)) return 6;
                        return params.data.type === 'COMPILATION' ? 7 : 10;
                    },
                    itemStyle: {
                        color: (params: CallbackDataParams) => {
                            const type = isCodeCacheChartEvent(params.data)
                                ? params.data.type
                                : 'COMPILATION';
                            return theme.token(codeCacheEventStyle(type).token)!;
                        },
                    },
                },
            ],
            dataZoom: chartDataZoomOptions(theme, {
                height: 32,
                bottom: 20,
                selectedDataBackground: true,
            }),
        };
    }, [data, themeRevision]);

    useEchartsOption(chartRef, option);

    return (
        <div
            ref={elementRef}
            role="img"
            aria-label="Free code cache over JVM uptime"
            className="h-150 min-h-0 w-full rounded-xl bg-card"
        />
    );
}