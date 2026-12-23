import type {DataZoomComponentOption, EChartsOption, TooltipComponentOption} from 'echarts';
import type {ChartTheme} from './chart-theme.ts';
import type {TimelineColor} from '../colors/timeline-colors.ts';

/**
 * Shared ECharts styling for every chart in the app: animation, colors,
 * typography, tooltip, axis, zoom and symbol defaults. Per-chart layout
 * (grid geometry, axis names, slider placement) stays in the chart itself.
 */

/** Charts are static snapshots; animating them only delays reading data. */
export const CHART_ANIMATION = false;

export const CHART_FONT_SIZE = {
    axisLabel: 11,
    tooltip: 12,
    header: 10,
    cell: 12,
} as const;

export const CHART_SYMBOL = {
    showLimit: 80,
    size: 5,
    selectedSize: 10,
    selectedBorderWidth: 2,
    selectedEmphasisScale: 1.2,
} as const;

export const CHART_LINE = {
    width: 1.5,
    areaOpacity: 0.07,
} as const;

export const CHART_GRID = {
    containLabel: true,
    left: 15,
    right: 25,
    top: 16,
    bottom: 90,
} as const;

export const CHART_TOOLTIP_EXTRA_CSS =
    'max-width: min(420px, calc(100vw - 32px)); overflow-wrap: anywhere; white-space: normal; box-shadow: none;';

export function chartBaseOption(theme: ChartTheme): Pick<EChartsOption, 'animation' | 'color' | 'textStyle'> {
    return {
        animation: CHART_ANIMATION,
        color: theme.line ? [theme.line] : undefined,
        textStyle: {color: theme.text, fontFamily: theme.fontFamily},
    };
}

export function chartTooltipStyle(theme: ChartTheme): TooltipComponentOption {
    return {
        trigger: 'item',
        confine: true,
        extraCssText: CHART_TOOLTIP_EXTRA_CSS,
        backgroundColor: theme.surface,
        borderColor: theme.border,
        borderWidth: 1,
        borderRadius: 8,
        padding: [8, 12],
        textStyle: {color: theme.text, fontFamily: theme.fontFamily, fontSize: CHART_FONT_SIZE.tooltip},
    };
}

export function chartAxisLabelStyle(theme: ChartTheme, margin?: number) {
    return {
        color: theme.muted,
        fontSize: CHART_FONT_SIZE.axisLabel,
        hideOverlap: true,
        ...(margin === undefined ? {} : {margin}),
    };
}

export function chartAxisLineStyle(theme: ChartTheme) {
    return {
        axisLine: {lineStyle: {color: theme.border}},
        axisTick: {lineStyle: {color: theme.border}},
    };
}

export function chartSplitLineStyle(theme: ChartTheme) {
    return {lineStyle: {color: theme.border, type: 'dashed' as const}};
}

export function chartGlobalLineSeriesStyle(theme: ChartTheme) {
    return {
        itemStyle: {color: theme.line, borderColor: theme.surface, borderWidth: 1},
        lineStyle: {color: theme.line, width: CHART_LINE.width},
        areaStyle: {color: theme.line, opacity: CHART_LINE.areaOpacity},
    };
}

export function chartSelectedItemStyle(theme: ChartTheme) {
    return {
        borderColor: theme.surface,
        borderWidth: CHART_SYMBOL.selectedBorderWidth,
        opacity: 1,
    };
}

export type ChartSliderLayout = {
    height: number;
    bottom: number;
    showDetail?: boolean;
    selectedDataBackground?: boolean;
};

export function chartDataZoomOptions(theme: ChartTheme, slider: ChartSliderLayout): DataZoomComponentOption[] {
    const lineColor = theme.line ?? theme.border;
    const selectedDataBackground = slider.selectedDataBackground
        ? {
            selectedDataBackground: {
                lineStyle: {color: lineColor, opacity: 0.6},
                areaStyle: theme.lineFaint
                    ? {color: theme.lineFaint, opacity: 1}
                    : {color: lineColor, opacity: 0.08},
            },
        }
        : {};

    return [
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
            filterMode: 'none',
            height: slider.height,
            bottom: slider.bottom,
            borderColor: theme.border,
            backgroundColor: 'transparent',
            fillerColor: theme.lineFaint ?? 'transparent',
            handleStyle: {color: theme.muted ?? theme.border},
            moveHandleStyle: {color: theme.border},
            textStyle: {color: theme.muted, fontSize: CHART_FONT_SIZE.axisLabel},
            dataBackground: {
                lineStyle: {color: theme.border, opacity: 0.6},
                areaStyle: {color: theme.border, opacity: 0.15},
            },
            ...(slider.showDetail === undefined ? {} : {showDetail: slider.showDetail}),
            ...selectedDataBackground,
        },
    ];
}

/** Resolves a timeline classification paint to the theme color ECharts can parse. */
export function chartPaintColor(theme: ChartTheme, paint: TimelineColor): string | undefined {
    return theme.token(paint.token, paint.alpha);
}

/** Marker style for a timeline event point; outlined paints use a hollow dot. */
export function chartPointStyle(theme: ChartTheme, color: string | undefined, outline: boolean) {
    return outline
        ? {color: theme.surface, borderColor: color}
        : {color};
}

/** Monospace font shorthand shared by every chart text node. */
export function chartMonoFont(fontFamily: string | undefined, size: number, weight?: number): string {
    return weight !== undefined
        ? `${weight} ${size}px ${fontFamily ?? 'monospace'}`
        : `${size}px ${fontFamily ?? 'monospace'}`;
}
