import type {EChartsOption} from 'echarts';
import type {Attempt} from '@/features/workbench/methods/details/view/timeline/types.ts';
import type {ChartTheme} from '@/lib/charts/chart-theme.ts';
import {
    CHART_FONT_SIZE,
    chartAxisLabelStyle,
    chartAxisLineStyle,
    chartBaseOption,
    chartDataZoomOptions,
    chartMonoFont,
    chartSplitLineStyle,
} from '@/lib/charts/chart-style.ts';
import {formatSeconds} from '@/lib/format.ts';
import {
    GRID_BOTTOM_PX,
    GRID_RIGHT_PX,
    HEADER_COLUMN_LABELS,
    ROW_HEIGHT_PX,
    RULER_HEIGHT_PX,
    TABLE_WIDTH_PX,
    ZOOM_SLIDER_BOTTOM_PX,
    ZOOM_SLIDER_HEIGHT_PX,
} from './CompileTimelineChartConstants.ts';
import {computeDomainMax, type TimelineRowModel} from './CompileTimelineChartModel.ts';
import {createRenderItem} from './CompileTimelineChartRenderItem.ts';

function formatAxisTick(value: number): string {
    if (value > 0 && value < 1) {
        return `${Number((value * 1000).toPrecision(3))} ms`;
    }
    return formatSeconds(value);
}

function buildTimelineOption(data: readonly Attempt[],
                             rows: TimelineRowModel[],
                             selectedAttemptKey: string | null | undefined,
                             theme: ChartTheme): EChartsOption {
    const domainMax = computeDomainMax(data.map(a => a.entry));
    const xAxisMax = domainMax > 0 ? domainMax + 0.05 : 1;
    const bodyBottomY = RULER_HEIGHT_PX + rows.length * ROW_HEIGHT_PX;

    return {
        ...chartBaseOption(theme),
        grid: {
            left: TABLE_WIDTH_PX,
            right: GRID_RIGHT_PX,
            top: RULER_HEIGHT_PX,
            bottom: GRID_BOTTOM_PX,
            containLabel: false,
        },
        graphic: [
            {
                type: 'rect' as const,
                silent: true,
                shape: {
                    x: 0,
                    y: 0,
                    width: TABLE_WIDTH_PX,
                    height: RULER_HEIGHT_PX
                },
                style: {
                    fill: theme.token('--muted', 0.6)
                },
            },
            {
                type: 'line' as const,
                silent: true,
                shape: {
                    x1: 0,
                    y1: RULER_HEIGHT_PX,
                    x2: TABLE_WIDTH_PX,
                    y2: RULER_HEIGHT_PX
                },
                style: {
                    stroke: theme.border,
                    lineWidth: 1
                },
            },
            {
                type: 'line' as const,
                silent: true,
                shape: {
                    x1: TABLE_WIDTH_PX,
                    y1: 0,
                    x2: TABLE_WIDTH_PX,
                    y2: bodyBottomY
                },
                style: {
                    stroke: theme.border,
                    lineWidth: 1
                },
            },
            ...HEADER_COLUMN_LABELS.map(col => ({
                type: 'text' as const,
                silent: true,
                style: {
                    x: col.x,
                    y: RULER_HEIGHT_PX / 2,
                    text: col.text,
                    fill: theme.muted,
                    font: chartMonoFont(theme.fontFamily, CHART_FONT_SIZE.header, 600),
                    verticalAlign: 'middle' as const,
                },
            })),
        ],
        xAxis: {
            type: 'value',
            position: 'top',
            min: 0,
            max: xAxisMax,
            axisLabel: {
                ...chartAxisLabelStyle(theme),
                formatter: formatAxisTick,
            },
            ...chartAxisLineStyle(theme),
            splitLine: chartSplitLineStyle(theme),
            splitNumber: 10,
        },
        yAxis: {
            type: 'category',
            data: rows.map(r => r.key),
            inverse: true,
            axisLabel: {
                show: false
            },
            axisLine: {
                show: false
            },
            axisTick: {
                show: false
            },
            splitLine: {
                show: false,
            },
        },
        dataZoom: chartDataZoomOptions(theme, {
            height: ZOOM_SLIDER_HEIGHT_PX,
            bottom: ZOOM_SLIDER_BOTTOM_PX,
            showDetail: false,
        }),
        series: [{
            id: 'method-timeline',
            type: 'custom',
            renderItem: createRenderItem({theme, rows, selectedAttemptKey}),
            clip: false,
            encode: {
                x: [1, 2, 3, 4, 5],
                y: 0,
            },
            data: rows.map((row, idx) => [
                idx,
                row.queueStart,
                row.queueEnd,
                row.compileStart,
                row.compileEnd,
                row.outcomeAt ?? row.fallbackAt,
            ]),
        }],
    };
}

export default buildTimelineOption