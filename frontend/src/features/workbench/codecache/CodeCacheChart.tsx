import {use as registerComponents} from 'echarts/core';
import {LineChart} from 'echarts/charts';
import {GridComponent, MarkPointComponent} from 'echarts/components';
import {SVGRenderer} from 'echarts/renderers';
import type {EChartsOption} from 'echarts';
import type {CallbackDataParams} from 'echarts/types/dist/shared';
import {useMemo} from 'react';
import {codeCacheEventStyle} from '@/lib/code-cache-event-colors.ts';
import {chartTheme} from '@/lib/chart-theme.ts';
import {
    CHART_GRID,
    chartAxisLabelStyle,
    chartBaseOption,
    chartDataZoomOptions,
    chartSplitLineStyle
} from '@/lib/chart-style.ts';
import type {CodeCacheEventInfo} from '@/lib/api/types.ts';
import {useEchartsChart, useEchartsOption} from '@/lib/charts/useEchartsChart.ts';
import {formatBytes, formatSeconds} from '@/lib/format.ts';

registerComponents([GridComponent, MarkPointComponent, LineChart, SVGRenderer]);

type CodeCacheChartProps = {
    data: readonly CodeCacheEventInfo[];
};

type CodeCacheChartEvent = {
    value: [number, number];
    type: CodeCacheEventInfo['type'];
};

function isCodeCacheChartEvent(data: CallbackDataParams['data']): data is CodeCacheChartEvent {
    return typeof data === 'object' && data !== null && 'type' in data && 'value' in data;
}

export function CodeCacheChart({data}: CodeCacheChartProps) {
    const {elementRef, chartRef, themeRevision} = useEchartsChart();

    const option = useMemo<EChartsOption>(() => {
        void themeRevision;

        const theme = chartTheme();
        const compilationColor = theme.token(codeCacheEventStyle('COMPILATION').token);

        const events: CodeCacheChartEvent[] = data.map(event => ({
            value: [event.timestampSeconds, event.freeCodeCacheBytes],
            type: event.type,
        }));

        return {
            ...chartBaseOption(theme),
            grid: {...CHART_GRID},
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
                        return params.data.type === 'COMPILATION' ? 6 : 10;
                    },
                    lineStyle: {color: compilationColor, width: 2},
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