import {CustomChart} from 'echarts/charts';
import {DataZoomComponent, GraphicComponent, GridComponent, TooltipComponent} from 'echarts/components';
import type {EChartsType} from 'echarts/core';
import {init, use as registerComponents} from 'echarts/core';
import {SVGRenderer} from 'echarts/renderers';
import {useEffect, useMemo, useRef, useState} from 'react';
import type {Attempt} from '@/features/workbench/methods/details/view/timeline/types.ts';
import {chartTheme} from '@/lib/chart-theme.ts';
import {GRID_BOTTOM_PX, ROW_HEIGHT_PX, RULER_HEIGHT_PX} from './compile-timeline-chart.constants.ts';
import {buildRowModels, type TimelineRowModel} from './compile-timeline-chart.model.ts';
import buildTimelineOption from './compile-timeline-chart.option.ts';
import {createRenderItem} from './compile-timeline-chart.render-item.ts';

registerComponents([CustomChart, DataZoomComponent, GraphicComponent, GridComponent, TooltipComponent, SVGRenderer]);

type CompileTimelineChartProps = {
    data: readonly Attempt[];
    selectedAttemptKey?: string | null;
    onSelect?: (key: string) => void;
    height?: number;
    className?: string;
};

/** Bumps a counter whenever the document's theme class changes, to force chart option recomputation. */
function useThemeRevision(): number {
    const [revision, setRevision] = useState(0);

    useEffect(() => {
        const observer = new MutationObserver(() => setRevision(r => r + 1));
        observer.observe(document.documentElement, {attributes: true, attributeFilter: ['class']});
        return () => observer.disconnect();
    }, []);

    return revision;
}

/**
 * Owns the ECharts instance lifecycle: init on mount, wire up row-click -> onRowClick,
 * resize-observe the container, and dispose on unmount. `rows` and `onRowClick` are read
 * through refs so the chart is created exactly once regardless of how often they change.
 */
function useEChartsInstance(containerRef: { current: HTMLDivElement | null },
                            rows: TimelineRowModel[],
                            onRowClick: ((key: string) => void) | undefined) {
    const chartRef = useRef<EChartsType | null>(null);
    const rowsRef = useRef(rows);
    const onRowClickRef = useRef(onRowClick);

    useEffect(() => {
        rowsRef.current = rows;
    }, [rows]);

    useEffect(() => {
        onRowClickRef.current = onRowClick;
    }, [onRowClick]);

    useEffect(() => {
        const element = containerRef.current;
        if (!element) return;

        const chart = init(element, undefined, {renderer: 'svg'});
        chartRef.current = chart;

        const handleClick = (params: { dataIndex?: unknown }) => {
            if (typeof params.dataIndex !== 'number') return;
            const row = rowsRef.current[params.dataIndex];
            if (row) onRowClickRef.current?.(row.key);
        };
        chart.on('click', handleClick);

        const resizeObserver = typeof ResizeObserver === 'undefined'
            ? null
            : new ResizeObserver(() => chart.resize());
        resizeObserver?.observe(element);

        return () => {
            chart.off('click', handleClick);
            resizeObserver?.disconnect();
            chart.dispose();
            chartRef.current = null;
        };
    }, [containerRef]);

    return chartRef;
}

export function CompileTimelineChart({
                                         data,
                                         selectedAttemptKey,
                                         onSelect,
                                         height,
                                         className,
                                     }: CompileTimelineChartProps) {
    const containerRef = useRef<HTMLDivElement>(null);
    const themeRevision = useThemeRevision();

    const rows = useMemo(() => buildRowModels(data), [data]);
    const chartRef = useEChartsInstance(containerRef, rows, onSelect);

    const theme = useMemo(() => {
        void themeRevision; // recompute (theme tokens may have changed) without being a direct input
        return chartTheme();
    }, [themeRevision]);

    const selectedKeyRef = useRef(selectedAttemptKey);
    useEffect(() => {
        selectedKeyRef.current = selectedAttemptKey;
    }, [selectedAttemptKey]);

    const appliedSelectedKeyRef = useRef<string | null | undefined>(null);
    useEffect(() => {
        chartRef.current?.setOption(
            buildTimelineOption(data, rows, selectedKeyRef.current, theme),
        );
        appliedSelectedKeyRef.current = selectedKeyRef.current;
    }, [chartRef, data, rows, theme]);

    useEffect(() => {
        if (appliedSelectedKeyRef.current === selectedAttemptKey) return;

        appliedSelectedKeyRef.current = selectedAttemptKey;
        chartRef.current?.setOption({
            series: [{
                id: 'method-timeline',
                renderItem: createRenderItem({theme, rows, selectedAttemptKey}),
            }],
        });
    }, [chartRef, rows, selectedAttemptKey, theme]);

    const computedHeight = height ?? RULER_HEIGHT_PX + data.length * ROW_HEIGHT_PX + GRID_BOTTOM_PX;

    return (
        <div
            ref={containerRef}
            role="img"
            aria-label="Method compilation timeline chart"
            className={className ?? 'min-w-0 flex-1'}
            style={{height: computedHeight}}
        />
    );
}