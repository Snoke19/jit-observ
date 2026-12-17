import {act, cleanup, render} from '@testing-library/react';
import type {CustomSeriesOption, CustomSeriesRenderItemAPI, CustomSeriesRenderItemParams, EChartsOption} from 'echarts';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {CompileTimelineChart} from '@/features/workbench/methods/details/view/timeline/CompileTimelineChart.tsx';
import {
    BADGE_HEIGHT_PX,
    BADGE_RADIUS_PX,
    BAR_HEIGHT_PX,
} from '@/features/workbench/methods/details/view/timeline/compile-timeline-chart.constants.ts';
import type {Attempt} from '@/features/workbench/methods/details/view/timeline/types.ts';
import {nmethod, queued, task, taskDone, timelineEntry} from './timelineEntry.ts';

const chart = vi.hoisted(() => ({
    setOption: vi.fn(),
    resize: vi.fn(),
    dispose: vi.fn(),
    on: vi.fn(),
    off: vi.fn(),
}));

vi.mock('echarts/core', () => ({
    init: () => chart,
    use: vi.fn(),
    graphic: {
        clipRectByRect: (
            target: { x: number; y: number; width: number; height: number },
            rect: { x: number; y: number; width: number; height: number },
        ) => {
            const x = Math.max(target.x, rect.x);
            const y = Math.max(target.y, rect.y);
            const x2 = Math.min(target.x + target.width, rect.x + rect.width);
            const y2 = Math.min(target.y + target.height, rect.y + rect.height);
            return x2 >= x && y2 >= y ? {x, y, width: x2 - x, height: y2 - y} : undefined;
        },
    },
}));

function capturedOption(): EChartsOption {
    const option = chart.setOption.mock.calls.at(-1)?.[0] as EChartsOption | undefined;
    if (!option) throw new Error('expected chart.setOption to have been called');
    return option;
}

function customSeries(option: EChartsOption): CustomSeriesOption {
    const series = Array.isArray(option.series) ? option.series[0] : option.series;
    return series as CustomSeriesOption;
}

function renderCustomItem(
    option: EChartsOption,
    dataIndex: number,
    domain: [number, number] = [0, 10],
    coordSys = {x: 288, y: 32, width: 1000, height: 120},
) {
    const series = customSeries(option);
    const scaleX = (xVal: number) =>
        coordSys.x + ((xVal - domain[0]) / (domain[1] - domain[0])) * coordSys.width;
    const rowHeight = 40;

    const params = {
        dataIndex,
        coordSys,
    } as unknown as CustomSeriesRenderItemParams;

    const api = {
        coord: ([x, y]: [number, number]) => [scaleX(x), coordSys.y + (y + 0.5) * rowHeight],
        size: () => [0, rowHeight],
        value: (dim: number) => {
            const row = (series.data as unknown[][])[dataIndex];
            return row?.[dim];
        },
    } as unknown as CustomSeriesRenderItemAPI;

    return series.renderItem?.(params, api);
}

function makeAttempt(key: string, overrides: Parameters<typeof timelineEntry>[0]): Attempt {
    return {key, entry: timelineEntry(overrides)};
}

describe('CompileTimelineChart', () => {
    beforeEach(() => {
        chart.setOption.mockClear();
        chart.resize.mockClear();
        chart.dispose.mockClear();
        chart.on.mockClear();
        chart.off.mockClear();
    });

    afterEach(() => {
        cleanup();
        document.documentElement.classList.remove('dark');
        document.documentElement.style.removeProperty('--warning');
        document.documentElement.style.removeProperty('--success');
        document.documentElement.style.removeProperty('--destructive');
    });

    it('renders queue and compilation intervals with expected coordinates', () => {
        const attempts = [
            makeAttempt('1', {
                compileId: '1',
                queued: queued(1),
                task: task(2),
                nmethod: nmethod(5),
                installed: true,
            }),
        ];

        render(<CompileTimelineChart data={attempts}/>);
        const option = capturedOption();
        const result = renderCustomItem(option, 0) as {
            type: string;
            children: Array<{ type: string; shape?: Record<string, unknown>; style?: Record<string, unknown> }>;
        };

        expect(result.type).toBe('group');
        // Header graphic elements include ID, TIER, LVL, KIND, OUTCOME
        const headerTexts = (option.graphic as Array<{ type: string; style?: { text?: string } }>)
            .filter(g => g.type === 'text')
            .map(g => g.style?.text);
        expect(headerTexts).toEqual(['ID', 'TIER', 'LVL', 'KIND', 'OUTCOME']);

        // Plot bars sit inside coordSys (x >= 288)
        const plotRects = result.children.filter(c => c.type === 'rect' && Number(c.shape?.x) >= 288 && Number(c.shape?.height) === BAR_HEIGHT_PX);
        const circles = result.children.filter(c => c.type === 'circle' && Number(c.shape?.cx) >= 288);
        expect(plotRects).toHaveLength(2);
        expect(plotRects[0].shape).toMatchObject({x: 288 + 100, width: 100});
        expect(plotRects[1].shape).toMatchObject({x: 288 + 200, width: 300});
        expect(circles).toHaveLength(1);
        expect(circles[0].shape).toMatchObject({cx: 288 + 500});
    });

    it('renders a diamond outcome marker for failed compilations', () => {
        const attempts = [
            makeAttempt('fail', {
                compileId: '2',
                queued: queued(1),
                task: task(3),
                taskDone: taskDone(4),
                taskFailed: true,
                installed: false,
                failureReason: 'oom',
            }),
        ];

        render(<CompileTimelineChart data={attempts}/>);
        const result = renderCustomItem(capturedOption(), 0) as {
            children: Array<{ type: string; shape?: { height?: number; x?: number } }>;
        };

        expect(result.children.filter(c => c.type === 'rect' && c.shape?.height === BAR_HEIGHT_PX)).toHaveLength(1);
        expect(result.children.filter(c => c.type === 'polygon')).toHaveLength(1);
    });

    it('renders a single-timestamp fallback marker when only queued or task timestamp is present', () => {
        const attempts = [
            makeAttempt('q', {compileId: '1', queued: queued(2.5), installed: false}),
            makeAttempt('t', {compileId: '2', task: task(4.0), installed: false}),
        ];

        render(<CompileTimelineChart data={attempts}/>);
        const option = capturedOption();

        const first = renderCustomItem(option, 0) as {
            children: Array<{ type: string; shape?: { cx?: number }; style?: { text?: string } }>;
        };
        const firstMarkers = first.children.filter(c => c.type === 'circle' && Number(c.shape?.cx) >= 288);
        expect(firstMarkers).toHaveLength(1);
        expect(firstMarkers[0].shape?.cx).toBe(288 + 250);

        const second = renderCustomItem(option, 1) as {
            children: Array<{ type: string; shape?: { cx?: number } }>;
        };
        const secondMarkers = second.children.filter(c => c.type === 'circle' && Number(c.shape?.cx) >= 288);
        expect(secondMarkers).toHaveLength(1);
        expect(secondMarkers[0].shape?.cx).toBe(288 + 400);
    });

    it('handles missing timestamps without producing invalid coordinates or dropping rows', () => {
        const attempts = [
            makeAttempt('empty', {compileId: '10', installed: false}),
            makeAttempt('valid', {compileId: '11', queued: queued(1), task: task(2), nmethod: nmethod(3)}),
        ];

        render(<CompileTimelineChart data={attempts}/>);
        const option = capturedOption();

        expect((option.yAxis as { data: string[] }).data).toEqual(['empty', 'valid']);
        const emptyRow = renderCustomItem(option, 0) as {
            children: Array<{ type: string; shape?: { height?: number; cx?: number }; style?: { text?: string } }>;
        };
        // Table cell ID still renders for missing-timestamp row, but no plot bars or markers
        expect(emptyRow.children.some(c => c.type === 'text' && c.style?.text === '#10')).toBe(true);
        expect(emptyRow.children.filter(c => c.type === 'rect' && c.shape?.height === BAR_HEIGHT_PX)).toHaveLength(0);
        expect(emptyRow.children.filter(c => c.type === 'circle' && Number(c.shape?.cx) >= 288)).toHaveLength(0);
        expect(renderCustomItem(option, 1)).not.toBeNull();
    });

    it('preserves input row ordering for multiple compilations without sorting', () => {
        const attempts = [
            makeAttempt('later', {compileId: '20', queued: queued(5), task: task(6), nmethod: nmethod(8)}),
            makeAttempt('earlier', {compileId: '19', queued: queued(1), task: task(2), nmethod: nmethod(3)}),
        ];

        render(<CompileTimelineChart data={attempts}/>);
        const option = capturedOption();

        expect((option.yAxis as { data: string[]; inverse: boolean }).data).toEqual(['later', 'earlier']);
        expect((option.yAxis as { inverse: boolean }).inverse).toBe(true);
    });

    it('configures horizontal dataZoom without filtering and clips zoomed intervals cleanly', () => {
        const attempts = [
            makeAttempt('1', {compileId: '1', queued: queued(1), task: task(3), nmethod: nmethod(6)}),
        ];

        render(<CompileTimelineChart data={attempts}/>);
        const option = capturedOption();
        const zooms = option.dataZoom as Array<{ type: string; xAxisIndex: number; filterMode: string }>;

        expect(zooms.map(z => z.type)).toEqual(['inside', 'slider']);
        expect(zooms.every(z => z.xAxisIndex === 0 && z.filterMode === 'none')).toBe(true);

        // Zoomed into [2, 5]: queue [1, 3] clips to [288, 288 + 333.33], compile [3, 6] clips to [288 + 333.33, 288 + 1000]
        const zoomed = renderCustomItem(option, 0, [2, 5]) as {
            children: Array<{ type: string; shape?: { x?: number; width?: number; height?: number } }>;
        };
        const rects = zoomed.children.filter(c => c.type === 'rect' && c.shape?.height === BAR_HEIGHT_PX);
        expect(rects[0].shape?.x).toBe(288);
        expect(rects[0].shape?.width).toBeCloseTo(333.33, 1);
        expect(rects[1].shape?.x).toBeCloseTo(288 + 333.33, 1);
        expect(rects[1].shape?.width).toBeCloseTo(666.67, 1);
    });

    it('recomputes option when the document theme class changes', async () => {
        document.documentElement.style.setProperty('--warning', 'rgb(200, 150, 0)');
        render(
            <CompileTimelineChart
                data={[makeAttempt('1', {compileId: '1', queued: queued(1), task: task(2)})]}
            />,
        );
        const initialCalls = chart.setOption.mock.calls.length;

        document.documentElement.style.setProperty('--warning', 'rgb(255, 200, 50)');
        await act(async () => {
            document.documentElement.classList.add('dark');
        });

        expect(chart.setOption.mock.calls.length).toBeGreaterThan(initialCalls);
    });

    it('renders tier and level badges with stock Badge dimensions and pill radius', () => {
        const attempts = [
            makeAttempt('1', {
                compileId: '77',
                queued: queued(1),
                task: {...task(2.5), compiler: 'C1', level: 'LEVEL_1'},
                nmethod: {...nmethod(4), compiler: 'C1', level: 'LEVEL_1'},
                installed: true,
            }),
        ];

        render(<CompileTimelineChart data={attempts}/>);
        const result = renderCustomItem(capturedOption(), 0) as {
            children: Array<{
                type: string;
                shape?: { height?: number; r?: number };
                style?: { font?: string; text?: string }
            }>;
        };

        const badgeRects = result.children.filter(c => c.type === 'rect' && c.shape?.height === BADGE_HEIGHT_PX);
        expect(badgeRects).toHaveLength(2);
        expect(badgeRects.every(r => r.shape?.r === BADGE_RADIUS_PX)).toBe(true);

        const c1Text = result.children.find(c => c.type === 'text' && c.style?.text === 'C1');
        expect(c1Text?.style?.font).toContain('500 12px');
    });

    it('calls onSelect when a chart item is clicked', () => {
        const onSelect = vi.fn();
        render(
            <CompileTimelineChart
                data={[makeAttempt('attempt-99', {compileId: '99', queued: queued(1), task: task(2)})]}
                onSelect={onSelect}
            />,
        );

        const clickHandler = chart.on.mock.calls.find(([ev]) => ev === 'click')?.[1] as
            | ((params: { dataIndex?: number }) => void)
            | undefined;
        expect(clickHandler).toBeDefined();

        clickHandler?.({dataIndex: 0});
        expect(onSelect).toHaveBeenCalledWith('attempt-99');
    });
});
