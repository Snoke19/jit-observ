import {cleanup, render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {EChartsOption} from 'echarts';
import {CompilationTimelineView} from '@/features/workbench/compilation-timeline/view/CompilationTimelineChartView.tsx';
import type {CompilationTimelineEvent, MethodOption} from '@/lib/api/types.ts';
import {toSrgb as toSrgbExpected} from '@/lib/charts/chart-theme.ts';
import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';

const indexCss = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf8');

function tokenValue(selector: string, name: string, seen: Set<string> = new Set()): string {
    const start = indexCss.indexOf(`${selector} {`);
    const end = indexCss.indexOf('\n}', start);
    const match = new RegExp(`${name.replaceAll('-', '\\-')}\\s*:\\s*([^;]+);`).exec(indexCss.slice(start, end));
    if (!match) {
        if (selector !== ':root') return tokenValue(':root', name, seen);
        throw new Error(`expected ${name} in the ${selector} block of index.css`);
    }
    if (seen.has(name)) throw new Error(`cyclic token reference: ${name}`);
    const nextSeen = new Set(seen).add(name);
    return match[1].trim().replace(/var\(\s*(--[\w-]+)\s*\)/g, (_, ref: string) =>
        tokenValue(selector, ref, nextSeen),
    );
}

const LIGHT_TIMELINE_GLOBAL_LINE = tokenValue(':root', '--timeline-global-line');
const LIGHT_WARNING = tokenValue(':root', '--warning');
const LIGHT_COMPILER_C1 = tokenValue(':root', '--compiler-c1');
const LIGHT_CARD = tokenValue(':root', '--card');
const LIGHT_MUTED_FOREGROUND = tokenValue(':root', '--muted-foreground');
const DARK_TIMELINE_GLOBAL_LINE = tokenValue('.dark', '--timeline-global-line');
const DARK_WARNING = tokenValue('.dark', '--warning');
const DARK_COMPILER_C1 = tokenValue('.dark', '--compiler-c1');
const DARK_CARD = tokenValue('.dark', '--card');

/**
 * Injects the actual `:root` and `.dark` token rules from index.css so theme
 * tests exercise real CSS cascade (toggling `.dark`) instead of inline-style
 * overrides, which would mask the stylesheet rules. Variables nested in
 * `var()` are flattened because jsdom does not resolve them. Caller removes it.
 */
function installIndexCssTokenStyles(): HTMLStyleElement {
    const rule = (selector: string): string => {
        const start = indexCss.indexOf(`${selector} {`);
        const end = indexCss.indexOf('\n}', start);
        if (start < 0 || end < 0) throw new Error(`expected the ${selector} block in index.css`);
        const body = indexCss.slice(start, end);
        const names = [...body.matchAll(/(--[\w-]+)\s*:/g)].map(match => match[1]);
        const declarations = names.map(name => `  ${name}: ${tokenValue(selector, name)};`).join('\n');
        return `${selector} {\n${declarations}\n}`;
    };
    const style = document.createElement('style');
    style.textContent = `${rule(':root')}\n${rule('.dark')}`;
    document.head.append(style);
    return style;
}

// WCAG relative luminance of an sRGB color string from `toSrgb`.
function relativeLuminance(srgb: string): number {
    const match = /^rgba?\((\d+), (\d+), (\d+)(?:, [\d.]+)?\)$/.exec(srgb);
    if (!match) throw new Error(`expected an rgb() color, got: ${srgb}`);
    const linear = [match[1], match[2], match[3]].map(channel => {
        const value = Number(channel) / 255;
        return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
    });
    return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2];
}

function contrastRatio(first: string, second: string): number {
    const a = relativeLuminance(first);
    const b = relativeLuminance(second);
    return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
}

const chart = vi.hoisted(() => ({
    setOption: vi.fn(),
    resize: vi.fn(),
    dispose: vi.fn(),
}));

vi.mock('echarts/core', () => ({
    init: () => chart,
    use: vi.fn(),
}));

function event(
    type: CompilationTimelineEvent['type'],
    timestampMillis: number | null,
    compileId: string | null,
): CompilationTimelineEvent {
    return {
        type,
        timestampMillis,
        compileId,
        method: null,
        compiler: null,
        compilationKind: null,
        level: null,
    };
}

function nmethod(timestampMillis: number, compileId: string): CompilationTimelineEvent {
    return event('NMETHOD', timestampMillis, compileId);
}

// Attaches a bare method ref (no name/signature, so no method block renders)
// so the event is eligible for a tooltip when `methodId` is selected.
function withMethod(item: CompilationTimelineEvent, methodId = 'm-1'): CompilationTimelineEvent {
    return {
        ...item,
        method: {methodId, methodName: null, signature: null, returnTypeName: null, paramTypeNames: null},
    };
}

function selectedMethod(methodId: string): MethodOption {
    return {
        methodId,
        methodName: 'work',
        signature: 'example.Sample',
        returnTypeName: null,
        paramTypeNames: null,
    };
}

function capturedOption(): EChartsOption {
    const option = chart.setOption.mock.calls.at(-1)?.[0] as EChartsOption | undefined;
    if (!option) throw new Error('expected the chart to receive an option');
    return option;
}

function seriesData(option: EChartsOption): unknown[] {
    const series = Array.isArray(option.series) ? option.series[0] : option.series;
    return (series as { data?: unknown[] }).data ?? [];
}

function onlySeries(option: EChartsOption): {
    showSymbol?: unknown;
    large?: unknown;
    sampling?: unknown;
    step?: unknown;
    areaStyle?: unknown;
    lineStyle?: unknown;
    itemStyle?: unknown;
    symbolSize?: unknown;
    emphasis?: unknown;
    tooltip?: unknown;
} {
    const series = option.series;
    const first = Array.isArray(series) ? series[0] : series;
    if (!first) throw new Error('expected a chart series');
    return first as {
        showSymbol?: unknown;
        large?: unknown;
        sampling?: unknown;
        step?: unknown;
        areaStyle?: unknown;
        lineStyle?: unknown;
        itemStyle?: unknown;
        symbolSize?: unknown;
        emphasis?: unknown;
        tooltip?: unknown
    };
}

function axisBounds(option: EChartsOption, axis: 'xAxis' | 'yAxis'): { min?: unknown; max?: unknown } {
    return option[axis] as { min?: unknown; max?: unknown };
}

function tooltipFormatter(option: EChartsOption): (params: unknown) => string {
    const tooltip = option.tooltip as { formatter?: (params: unknown) => string } | undefined;
    if (!tooltip?.formatter) throw new Error('expected a tooltip formatter');
    return tooltip.formatter;
}

type SeriesLike = {
    name?: unknown;
    type?: unknown;
    data?: unknown[];
    symbolSize?: unknown;
    itemStyle?: unknown;
    tooltip?: { trigger?: unknown; formatter?: (params: unknown) => string }
};

function allSeries(option: EChartsOption): SeriesLike[] {
    const series = option.series;
    return (Array.isArray(series) ? series : series ? [series] : []) as SeriesLike[];
}

function selectedSeries(option: EChartsOption): SeriesLike | undefined {
    return allSeries(option).find(series => series.name === 'Selected method');
}

function itemCoordinates(item: unknown): unknown[] {
    if (Array.isArray(item)) return item;
    if (item && typeof item === 'object' && 'value' in item) return (item as { value: unknown[] }).value;
    return [];
}

function selectedPointColors(option: EChartsOption): unknown[] {
    return (selectedSeries(option)?.data ?? []).map(item => {
        if (!item || typeof item !== 'object') return undefined;
        return (item as { itemStyle?: { color?: unknown } }).itemStyle?.color;
    });
}

function formatScatterItem(option: EChartsOption, dataIndex: number): string {
    const scatter = selectedSeries(option);
    if (!scatter) throw new Error('expected a selected-method scatter series');
    const item = scatter.data?.[dataIndex];
    const formatter = scatter.tooltip?.formatter ?? tooltipFormatter(option);
    return formatter({
        seriesType: 'scatter',
        seriesName: scatter.name,
        seriesIndex: allSeries(option).indexOf(scatter),
        dataIndex,
        data: item,
        value: itemCoordinates(item),
    });
}

// Hovers the first plotted point at `x` across every scatter series (global and,
// when a method is selected, the selected-method overlay) and formats its tooltip.
// Falls back to the global line formatter (which resolves no carried point) when
// nothing is plotted at `x`.
function formatTooltip(option: EChartsOption, x: number): string {
    const scatterSeries = allSeries(option).filter(series => series.type === 'scatter');
    // The selected-method overlay is drawn on top (z: 10), so when it exists a
    // hovered `x` resolves to its event first; otherwise fall back to the global
    // scatter series that holds every event.
    const ordered = [...scatterSeries].sort((a, b) =>
        (b.name === 'Selected method' ? 1 : 0) - (a.name === 'Selected method' ? 1 : 0),
    );
    for (const scatter of ordered) {
        const dataIndex = (scatter.data ?? []).findIndex(item => itemCoordinates(item)[0] === x);
        if (dataIndex >= 0) {
            const item = scatter.data?.[dataIndex];
            const formatter = scatter.tooltip?.formatter ?? tooltipFormatter(option);
            return formatter({
                seriesType: 'scatter',
                seriesName: scatter.name,
                seriesIndex: allSeries(option).indexOf(scatter),
                dataIndex,
                data: item,
                value: itemCoordinates(item),
            });
        }
    }

    // No plotted point at this x: hover reaches only the global line, which carries
    // no `TimelinePoint`, so the tooltip resolves to empty.
    return tooltipFormatter(option)({
        seriesType: 'line',
        seriesName: 'JIT events',
        seriesIndex: 0,
        dataIndex: 0,
        value: [x, 0],
        data: [x, 0],
    });
}

function eventRows(html: string): number[] {
    return [...html.matchAll(/Event ([\d,]+)/g)].map(match =>
        Number(match[1].replaceAll(',', '')),
    );
}

beforeEach(() => {
    chart.setOption.mockClear();
    vi.stubGlobal('ResizeObserver', undefined);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

describe('CompilationTimelineView', () => {
    it('shows the page heading', () => {
        render(<CompilationTimelineView events={[]}/>);

        expect(screen.getByRole('heading', {name: 'Compilation Timeline'})).toBeTruthy();
    });

    it('gives the chart an accessible name', () => {
        render(<CompilationTimelineView events={[nmethod(0, '1')]}/>);

        expect(screen.getByRole('img', {name: 'Compilation timeline chart'})).toBeTruthy();
    });

    it('shows no selected method card when nothing is selected', () => {
        render(<CompilationTimelineView events={[]} selectedMethod={null} selectedMethodHref={null}/>);

        expect(screen.queryByRole('link')).toBeNull();
        expect(screen.queryByText(/selected method/i)).toBeNull();
    });

    it('shows the selected method as a context card link below the heading', () => {
        render(
            <MemoryRouter>
                <CompilationTimelineView
                    events={[]}
                    selectedMethod={{
                        methodId: 'm-1',
                        methodName: 'compute',
                        signature: 'com.demo.Alpha',
                        returnTypeName: 'int',
                        paramTypeNames: ['int'],
                    }}
                    selectedMethodHref="/workspaces/ws-1/sessions/sess-1/methods/m-1"
                />
            </MemoryRouter>,
        );

        const link = screen.getByRole('link', {name: /compute/});
        expect(link.getAttribute('href')).toBe('/workspaces/ws-1/sessions/sess-1/methods/m-1');
        // Card chrome: subtle border, hover/focus background, visible focus ring.
        expect(link.className).toContain('rounded-md');
        expect(link.className).toContain('border-border');
        expect(link.className).toContain('hover:bg-muted/60');
        expect(link.className).toContain('focus-visible:bg-muted/60');
        expect(link.className).toContain('focus-visible:ring-2');
        expect(link.className).toContain('focus-visible:ring-ring');
        expect(link.className).toContain('max-w-full');
        expect(screen.getByText('View method details')).toBeTruthy();
        // Code icon and ArrowUpRight indicator are decorative SVGs inside the card.
        expect(link.querySelectorAll('svg')).toHaveLength(2);
        expect(link.textContent).toContain('int');
        expect(link.textContent).toContain('compute(int)');
        expect(link.textContent).toContain('com.demo.');
        expect(link.textContent).toContain('Alpha');
        const heading = screen.getByRole('heading', {name: 'Compilation Timeline'});
        expect(heading.compareDocumentPosition(link) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it('removes the selected method card when the selection is cleared', () => {
        const selectedMethod = {
            methodId: 'm-1',
            methodName: 'compute',
            signature: 'com.demo.Alpha',
            returnTypeName: 'int',
            paramTypeNames: ['int'],
        };
        const {rerender} = render(
            <MemoryRouter>
                <CompilationTimelineView events={[]} selectedMethod={selectedMethod}
                                         selectedMethodHref="/workspaces/ws-1/sessions/sess-1/methods/m-1"/>
            </MemoryRouter>,
        );
        expect(screen.getByRole('link', {name: /compute/})).toBeTruthy();

        rerender(
            <MemoryRouter>
                <CompilationTimelineView events={[]} selectedMethod={null} selectedMethodHref={null}/>
            </MemoryRouter>,
        );

        expect(screen.queryByRole('link')).toBeNull();
    });

    it('plots chronological indexes as [timestamp, index] series data', () => {
        render(<CompilationTimelineView events={[
            nmethod(1, '9'),
            event('QUEUE', 2, '2'),
            nmethod(3, '5'),
        ]}/>);

        expect(seriesData(capturedOption())).toEqual([[1, 1], [2, 2], [3, 3]]);
    });

    it('keeps every point that shares a timestamp', () => {
        render(<CompilationTimelineView events={[
            event('QUEUE', 1.25, '12'),
            nmethod(1.25, '13'),
            nmethod(1.3, '14'),
        ]}/>);

        const data = seriesData(capturedOption());
        expect(data).toHaveLength(3);
        expect(data[0]).toEqual([1.25, 1]);
        expect(data[1]).toEqual([1.25, 2]);
    });

    it('pads the y axis above the last point', () => {
        render(<CompilationTimelineView events={[
            nmethod(0, '9'),
            nmethod(10, '2'),
            nmethod(20, '5'),
        ]}/>);

        const yAxis = axisBounds(capturedOption(), 'yAxis');
        expect(yAxis.min).toBe(0);
        expect(yAxis.max).toBe(5);
    });

    it('pads the y axis by five percent for a large event count', () => {
        render(<CompilationTimelineView events={
                                            Array.from({length: 200}, (_, index) => nmethod(index * 0.5, String(index + 1)))
                                        }/>);

        const option = capturedOption();
        const yAxis = axisBounds(option, 'yAxis');
        expect(yAxis.max).toBe(210);
        expect(seriesData(option)).toHaveLength(200);
    });

    it('leaves the x axis maximum at dataMax without artificial padding', () => {
        const {rerender} = render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(90, '2')]}/>);

        expect(axisBounds(capturedOption(), 'xAxis').max).toBe('dataMax');

        rerender(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(0.5, '2')]}/>);

        expect(axisBounds(capturedOption(), 'xAxis').max).toBe('dataMax');
    });

    it('pads the y axis for a single-event session', () => {
        render(<CompilationTimelineView events={[event('QUEUE', 4, '7')]}/>);

        const option = capturedOption();
        expect(axisBounds(option, 'yAxis').min).toBe(0);
        expect(axisBounds(option, 'yAxis').max).toBe(3);
    });

    it('draws a step line with area fill and no animation', () => {
        render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(1, '2')]}/>);

        const option = capturedOption();
        expect(option.animation).toBe(false);
        expect(option.animationDuration).toBeUndefined();
        expect(option.animationEasing).toBeUndefined();
        expect(onlySeries(option).emphasis).toBeUndefined();
        expect(onlySeries(option).tooltip).toEqual({show: false});
        expect(onlySeries(option).areaStyle).toEqual(expect.objectContaining({opacity: 0.07}));
    });

    it('styles the global line, grid, tooltip and zoom from the semantic chart tokens', () => {
        const root = document.documentElement;
        root.style.setProperty('--timeline-global-line', 'oklch(0.48 0.035 255)');
        root.style.setProperty('--chart-1', 'oklch(0.68 0.09 250)');
        root.style.setProperty('--warning', 'oklch(0.476 0.114 75)');
        root.style.setProperty('--compiler-c1', LIGHT_COMPILER_C1);
        root.style.setProperty('--border', 'oklch(0.89 0.006 255)');
        root.style.setProperty('--card', LIGHT_CARD);
        root.style.setProperty('--muted-foreground', 'oklch(0.5 0.01 255)');
        root.style.setProperty('--foreground', 'oklch(0.24 0.008 255)');
        try {
            render(<CompilationTimelineView events={[
                withMethod(event('QUEUE', 0, '1')),
                {...withMethod(nmethod(1, '2')), compiler: 'C1'},
            ]}
                                            selectedMethod={selectedMethod('m-1')}/>);

            const option = capturedOption();
            const line = toSrgbExpected('oklch(0.48 0.035 255)');
            expect(option.color).toEqual([line]);
            expect(onlySeries(option).lineStyle).toEqual({color: line, width: 1.5});
            expect(onlySeries(option).areaStyle).toEqual({color: line, opacity: 0.07});
            expect(onlySeries(option).symbolSize).toBe(5);
            expect(onlySeries(option).itemStyle).toEqual({
                color: line,
                borderColor: toSrgbExpected(LIGHT_CARD),
                borderWidth: 1,
            });

            const scatter = selectedSeries(option);
            expect(scatter?.symbolSize).toBe(10);
            expect(scatter?.itemStyle).toEqual({
                borderColor: toSrgbExpected(LIGHT_CARD),
                borderWidth: 2,
                opacity: 1,
            });
            expect(selectedPointColors(option)).toEqual([
                toSrgbExpected('oklch(0.476 0.114 75)', 0.45),
                toSrgbExpected(LIGHT_COMPILER_C1),
            ]);

            const xAxis = option.xAxis as Record<string, { show?: unknown }>;
            const yAxis = option.yAxis as {
                splitLine?: { lineStyle?: unknown };
                axisLabel?: { color?: unknown; fontSize?: unknown };
            };
            expect(xAxis.splitLine?.show).toBe(false);
            expect(yAxis.splitLine?.lineStyle).toEqual({
                color: toSrgbExpected('oklch(0.89 0.006 255)'),
                type: 'dashed'
            });
            expect(yAxis.axisLabel?.fontSize).toBe(11);

            const tooltip = option.tooltip as {
                backgroundColor?: unknown;
                borderRadius?: unknown;
                extraCssText?: unknown
            };
            expect(tooltip.backgroundColor).toBe(toSrgbExpected(LIGHT_CARD));
            expect(tooltip.borderRadius).toBe(8);
            expect(tooltip.extraCssText).toContain('box-shadow: none');

            const zoom = (option.dataZoom as Array<Record<string, unknown>>)[1];
            expect(zoom.fillerColor).toBe(toSrgbExpected('oklch(0.48 0.035 255)', 0.08));
            expect(zoom.selectedDataBackground).toEqual({
                lineStyle: {color: line, opacity: 0.6},
                areaStyle: {color: toSrgbExpected('oklch(0.48 0.035 255)', 0.08), opacity: 1},
            });
            expect(zoom.handleStyle).toEqual({color: toSrgbExpected('oklch(0.5 0.01 255)')});
            expect(zoom.textStyle).toEqual({color: toSrgbExpected('oklch(0.5 0.01 255)'), fontSize: 11});
        } finally {
            for (const name of ['--timeline-global-line', '--chart-1', '--warning', '--compiler-c1', '--border', '--card', '--muted-foreground', '--foreground']) {
                root.style.removeProperty(name);
            }
        }
    });

    it('rebuilds the chart option with current theme tokens when the theme class changes', async () => {
        const root = document.documentElement;
        const style = installIndexCssTokenStyles();
        const expectThemeColors = (globalLine: string, card: string) => {
            const option = capturedOption();
            const line = toSrgbExpected(globalLine);
            expect(option.color).toEqual([line]);
            expect(onlySeries(option).lineStyle).toEqual({color: line, width: 1.5});
            expect(onlySeries(option).areaStyle).toEqual({color: line, opacity: 0.07});
            expect((option.tooltip as { backgroundColor?: unknown }).backgroundColor).toBe(toSrgbExpected(card));
            const zoom = (option.dataZoom as Array<Record<string, unknown>>)[1];
            expect(zoom.fillerColor).toBe(toSrgbExpected(globalLine, 0.08));
            expect(zoom.selectedDataBackground).toEqual({
                lineStyle: {color: line, opacity: 0.6},
                areaStyle: {color: toSrgbExpected(globalLine, 0.08), opacity: 1},
            });
        };
        try {
            render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(1, '2')]}/>);
            expectThemeColors(LIGHT_TIMELINE_GLOBAL_LINE, LIGHT_CARD);

            root.classList.add('dark');

            await waitFor(() => {
                expectThemeColors(DARK_TIMELINE_GLOBAL_LINE, DARK_CARD);
            });

            root.classList.remove('dark');

            await waitFor(() => {
                expectThemeColors(LIGHT_TIMELINE_GLOBAL_LINE, LIGHT_CARD);
            });
        } finally {
            root.classList.remove('dark');
            style.remove();
        }
    });

    it('keeps the global line token visible and distinct from semantic colors in both themes', () => {
        const semanticTokens = [
            '--compiler-c1',
            '--compiler-c1-deep',
            '--compiler-c2',
            '--compiler-c2-deep',
            '--compiler-stub',
            '--compiler-stub-deep',
            '--compiler-aot',
            '--compiler-aot-deep',
            '--compiler-unloaded',
            '--compiler-stale',
            '--level-0',
            '--level-1',
            '--level-2',
            '--level-3',
            '--level-4',
            '--warning',
            '--success',
            '--destructive',
            '--timeline-event-queue',
            '--timeline-event-nmethod',
        ];
        for (const selector of [':root', '.dark']) {
            const line = toSrgbExpected(tokenValue(selector, '--timeline-global-line'));
            expect(contrastRatio(line, toSrgbExpected(tokenValue(selector, '--card')))).toBeGreaterThanOrEqual(3);
            for (const token of semanticTokens) {
                expect(line).not.toBe(toSrgbExpected(tokenValue(selector, token)));
            }
        }
    });

    it('uses the event point colors and card border after a theme switch', async () => {
        const root = document.documentElement;
        const style = installIndexCssTokenStyles();
        try {
            render(<CompilationTimelineView events={[
                withMethod(event('QUEUE', 0, '0')),
                {...withMethod(nmethod(1, '1')), compiler: 'C1'},
            ]}
                                            selectedMethod={selectedMethod('m-1')}/>);
            expect(selectedPointColors(capturedOption())).toEqual([
                toSrgbExpected(LIGHT_WARNING, 0.45),
                toSrgbExpected(LIGHT_COMPILER_C1),
            ]);
            expect(selectedSeries(capturedOption())?.itemStyle).toEqual({
                borderColor: toSrgbExpected(LIGHT_CARD),
                borderWidth: 2,
                opacity: 1,
            });

            root.classList.add('dark');

            await waitFor(() => {
                expect(selectedPointColors(capturedOption())).toEqual([
                    toSrgbExpected(DARK_WARNING, 0.45),
                    toSrgbExpected(DARK_COMPILER_C1),
                ]);
                expect(selectedSeries(capturedOption())?.itemStyle).toEqual({
                    borderColor: toSrgbExpected(DARK_CARD),
                    borderWidth: 2,
                    opacity: 1,
                });
            });
        } finally {
            root.classList.remove('dark');
            style.remove();
        }
    });

    it('keeps the selected marker colors at at least 3:1 against the card in both themes', () => {
        // WCAG 1.4.11 non-text contrast for the solid marker fill on its card surface.
        expect(contrastRatio(toSrgbExpected(LIGHT_COMPILER_C1), toSrgbExpected(LIGHT_CARD))).toBeGreaterThanOrEqual(3);
        expect(contrastRatio(toSrgbExpected(DARK_COMPILER_C1), toSrgbExpected(DARK_CARD))).toBeGreaterThanOrEqual(3);
    });

    it('colors selected method points by event type and compiler classification from Method Details', () => {
        const style = installIndexCssTokenStyles();
        try {
            render(<CompilationTimelineView events={[
                withMethod(event('QUEUE', 0, '1')),
                {...withMethod(nmethod(1, '2')), compiler: 'C1'},
                {...withMethod(nmethod(2, '3')), compiler: 'C2'},
                {...withMethod(nmethod(3, '4')), compiler: 'C1', compilationKind: 'OSR'},
                {...withMethod(nmethod(4, '5')), compilationKind: 'UNKNOWN'},
                {...withMethod(nmethod(5, '6')), compilationKind: 'UNLOADED'},
                withMethod(nmethod(6, '7')),
            ]}
                                            selectedMethod={selectedMethod('m-1')}/>);

            const option = capturedOption();
            expect(selectedPointColors(option)).toEqual([
                toSrgbExpected(LIGHT_WARNING, 0.45),
                toSrgbExpected(tokenValue(':root', '--compiler-c1')),
                toSrgbExpected(tokenValue(':root', '--compiler-c2')),
                toSrgbExpected(tokenValue(':root', '--compiler-c1-deep')),
                toSrgbExpected(LIGHT_CARD),
                toSrgbExpected(tokenValue(':root', '--compiler-unloaded')),
                toSrgbExpected(LIGHT_MUTED_FOREGROUND),
            ]);
            const items = (selectedSeries(option)?.data ?? []) as Array<{
                itemStyle?: Record<string, unknown>
            }>;
            expect(items.map(item => item.itemStyle)).toEqual([
                {color: toSrgbExpected(LIGHT_WARNING, 0.45)},
                {color: toSrgbExpected(tokenValue(':root', '--compiler-c1'))},
                {color: toSrgbExpected(tokenValue(':root', '--compiler-c2'))},
                {color: toSrgbExpected(tokenValue(':root', '--compiler-c1-deep'))},
                {
                    color: toSrgbExpected(LIGHT_CARD),
                    borderColor: toSrgbExpected(LIGHT_MUTED_FOREGROUND),
                },
                {color: toSrgbExpected(tokenValue(':root', '--compiler-unloaded'))},
                {color: toSrgbExpected(LIGHT_MUTED_FOREGROUND)},
            ]);
        } finally {
            style.remove();
        }
    });

    it('keeps every point of a large dataset without lossy sampling', () => {
        const {rerender} = render(<CompilationTimelineView events={[
            nmethod(0, '1'),
            nmethod(1, '2'),
        ]}/>);

        let series = onlySeries(capturedOption());
        expect(series.large).toBeUndefined();
        expect(series.sampling).toBe('none');
        expect(series.step).toBe('end');

        rerender(<CompilationTimelineView events={
                                              Array.from({length: 2001}, (_, index) => nmethod(index, String(index + 1)))
                                          }/>);

        series = onlySeries(capturedOption());
        expect(series.large).toBeUndefined();
        expect(series.sampling).toBe('none');

        const data = seriesData(capturedOption());
        expect(data).toHaveLength(2001);
        expect(data[0]).toEqual([0, 1]);
        expect(data[2000]).toEqual([2000, 2001]);
        expect(new Set(data.map(point => (point as number[])[1])).size).toBe(2001);
    });

    it('caps the tooltip width so long method names wrap instead of overflowing', () => {
        render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(10, '2')]}/>);

        const tooltip = capturedOption().tooltip as { extraCssText?: unknown };
        expect(tooltip.extraCssText).toContain('max-width: min(420px');
        expect(tooltip.extraCssText).toContain('overflow-wrap: anywhere');
        // Overrides ECharts' hard-coded `white-space: nowrap` on the tooltip.
        expect(tooltip.extraCssText).toContain('white-space: normal');
    });

    it('configures horizontal inside and slider zoom without touching the y axis', () => {
        render(<CompilationTimelineView events={[nmethod(0, '1'), nmethod(10, '2')]}/>);

        const dataZoom = capturedOption().dataZoom as Array<Record<string, unknown>>;
        expect(dataZoom).toEqual([
            expect.objectContaining({
                type: 'inside',
                xAxisIndex: 0,
                filterMode: 'none',
                zoomOnMouseWheel: true,
                moveOnMouseMove: true,
                moveOnMouseWheel: false,
            }),
            expect.objectContaining({type: 'slider', xAxisIndex: 0}),
        ]);
        expect(dataZoom.every(zoom => zoom.yAxisIndex === undefined)).toBe(true);
    });

    it('does not show another method event sharing the hovered timestamp', () => {
        const events = [
            withMethod(nmethod(5, '45'), 'm-a'),
            withMethod(nmethod(5, '42'), 'm-b'),
        ];
        render(<CompilationTimelineView events={events} selectedMethod={selectedMethod('m-a')}/>);

        const html = formatScatterItem(capturedOption(), 0);
        expect(eventRows(html)).toEqual([1]);
        expect(html).toContain('Compile ID: 45');
        expect(html).not.toContain('Compile ID: 42');
        expect(html).not.toContain('Event 2');

        // Hovering the global-only dot for the other method yields no selected-method tooltip.
        const globalHtml = tooltipFormatter(capturedOption())({
            seriesType: 'line',
            seriesName: 'JIT events',
            seriesIndex: 0,
            dataIndex: 1,
            value: [5, 2],
            data: [5, 2],
        });
        expect(globalHtml).toBe('');

        // A scatter param carrying another method's point is rejected by the methodId guard.
        const staleHtml = tooltipFormatter(capturedOption())({
            seriesType: 'scatter',
            seriesName: 'Selected method',
            seriesIndex: 1,
            dataIndex: 1,
            value: [5, 2],
            data: {value: [5, 2], point: {timestamp: 5, index: 2, event: events[1]}},
        });
        expect(staleHtml).toBe('');
    });

    it('returns an empty tooltip for values without plotted points', () => {
        render(<CompilationTimelineView events={[withMethod(nmethod(1, '1'))]}
                                        selectedMethod={selectedMethod('m-1')}/>);

        const format = tooltipFormatter(capturedOption());
        expect(format([{value: [999, 1]}])).toBe('');
        expect(format([{value: 'not-an-array'}])).toBe('');
        expect(format([{value: [1]}])).toBe('');
        expect(format([{value: [Number.NaN, 1]}])).toBe('');
        expect(format({
            seriesName: 'Selected method',
            dataIndex: 0,
            value: [1, 1],
            data: {value: [1, 1], point: {timestamp: 1, index: 1, event: withMethod(nmethod(1, '1'))}},
        })).toContain('Event 1');
        // No carried point: the resolver must not guess by index or timestamp.
        expect(format({seriesName: 'Selected method', dataIndex: 0, value: [1, 1]})).toBe('');
        expect(format([])).toBe('');
        expect(format(undefined)).toBe('');
    });

    it('notes dropped events in plural form', () => {
        render(<CompilationTimelineView events={[
            nmethod(1, '1'),
            event('QUEUE', null, '2'),
            event('NMETHOD', Number.NaN, '3'),
        ]}/>);

        expect(screen.getByText('2 events without a valid timestamp were excluded.')).toBeTruthy();
    });

    it('notes a dropped event in singular form', () => {
        render(<CompilationTimelineView events={[
            nmethod(1, '1'),
            event('QUEUE', null, '2'),
        ]}/>);

        expect(screen.getByText('1 event without a valid timestamp was excluded.')).toBeTruthy();
    });

    it('shows an empty state when no event has a valid timestamp', () => {
        const {container} = render(<CompilationTimelineView events={[
            event('QUEUE', null, '7'),
            event('NMETHOD', Number.NaN, '8'),
        ]}/>);

        expect(screen.getByText('No compilation events with a valid timestamp to plot for this session.')).toBeTruthy();
        expect(container.querySelector('[role="img"]')).toBeNull();
        expect(chart.setOption).not.toHaveBeenCalled();
    });

    it('does not invent a no-arg signature when the parameter list is unknown', () => {
        const sparse: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-sparse',
                methodName: 'work',
                signature: 'example.Sample',
                returnTypeName: null,
                paramTypeNames: null,
            },
        };
        render(<CompilationTimelineView events={[sparse]} selectedMethod={selectedMethod('m-sparse')}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('title="example.Sample.work"');
        expect(html).toContain('>example.</span>');
        expect(html).toContain('>Sample</span>');
        expect(html).not.toContain('work()');
        expect(html).toContain('>work</span>');
        expect(html).not.toContain('>(</span>');
        expect(html).not.toContain('>)</span>');
    });

    it('renders empty parentheses for a known-empty parameter list', () => {
        const noArgs: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-no-args',
                methodName: 'work',
                signature: 'example.Sample',
                returnTypeName: null,
                paramTypeNames: [],
            },
        };
        render(<CompilationTimelineView events={[noArgs]} selectedMethod={selectedMethod('m-no-args')}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('title="example.Sample.work()"');
        expect(html).toContain('>(</span>');
        expect(html).toContain('>)</span>');
    });

    it('qualifies constructors and class-only members with the declaring class', () => {
        const constructorEvent: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-ctor',
                methodName: '<init>',
                signature: 'com.example.Worker',
                returnTypeName: null,
                paramTypeNames: ['int'],
            },
        };
        const classOnly: CompilationTimelineEvent = {
            ...event('NMETHOD', 6, '46'),
            method: {
                methodId: 'm-class-only',
                methodName: null,
                signature: 'example.Sample',
                returnTypeName: null,
                paramTypeNames: null,
            },
        };
        const events = [constructorEvent, classOnly];
        const {rerender} = render(<CompilationTimelineView events={events}
                                                           selectedMethod={selectedMethod('m-ctor')}/>);

        const constructorHtml = formatTooltip(capturedOption(), 5);
        // Without the class both constructors would read `<init>(int)` alike.
        expect(constructorHtml).toContain('title="com.example.Worker.&lt;init&gt;(int)"');
        expect(constructorHtml).toContain('>com.example.</span>');
        expect(constructorHtml).toContain('>Worker</span>');
        expect(constructorHtml).toContain('&lt;init&gt;');
        expect(constructorHtml).not.toContain('>Sample</span>');

        rerender(<CompilationTimelineView events={events} selectedMethod={selectedMethod('m-class-only')}/>);

        const classOnlyHtml = formatTooltip(capturedOption(), 6);
        expect(classOnlyHtml).toContain('title="example.Sample"');
        expect(classOnlyHtml).toContain('>example.</span>');
        expect(classOnlyHtml).toContain('>Sample</span>');
    });

    it('shows no return type for constructors recorded with one', () => {
        // Timeline refs have no constructor flag; the <init> name is the marker,
        // so a stray return type must not leak into the title.
        const constructorEvent: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-ctor',
                methodName: '<init>',
                signature: 'com.example.Worker',
                returnTypeName: 'void',
                paramTypeNames: ['int'],
            },
        };
        render(<CompilationTimelineView events={[constructorEvent]} selectedMethod={selectedMethod('m-ctor')}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('title="com.example.Worker.&lt;init&gt;(int)"');
        expect(html).not.toContain('void');
    });

    it('renders the return type without a declaring class when the member name is unavailable', () => {
        const returnOnly: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-return-only',
                methodName: null,
                signature: 'example.Sample',
                returnTypeName: 'int',
                paramTypeNames: ['long'],
            },
        };
        render(<CompilationTimelineView events={[returnOnly]} selectedMethod={selectedMethod('m-return-only')}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).toContain('title="int (long)"');
        expect(html).toContain('>int</span>');
        expect(html).toContain('>long</span>');
        expect(html).not.toContain('example.');
        expect(html).not.toContain('Sample');
        expect(html).not.toContain('null');
        expect(html).not.toContain('undefined');
    });

    it('omits the method block when neither member name nor declaring class was recorded', () => {
        const fragmentsOnly: CompilationTimelineEvent = {
            ...event('QUEUE', 5, '45'),
            method: {
                methodId: 'm-fragments',
                methodName: null,
                signature: null,
                returnTypeName: 'int',
                paramTypeNames: ['long'],
            },
        };
        render(<CompilationTimelineView events={[fragmentsOnly]} selectedMethod={selectedMethod('m-fragments')}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).not.toContain('title="int');
        expect(html).not.toContain('>(long)</span>');
    });

    it('omits absent optional tooltip metadata instead of rendering placeholders', () => {
        render(<CompilationTimelineView events={[withMethod(event('QUEUE', 60, ''))]}
                                        selectedMethod={selectedMethod('m-1')}/>);

        const html = formatTooltip(capturedOption(), 60);

        expect(html).toContain('Event 1');
        expect(html).toContain('Queued');
        expect(html).not.toContain('Compile ID');
        expect(html).not.toContain('null');
        expect(html).not.toContain('undefined');
        expect(html).not.toContain('N/A');
    });

    it('escapes dynamic tooltip text before inserting it into HTML', () => {
        const hostile: CompilationTimelineEvent = {
            ...event('NMETHOD', 5, '<script>alert(1)</script>'),
            method: {
                methodId: 'm-hostile',
                methodName: '<img src=x onerror="alert(1)">',
                signature: null,
                returnTypeName: null,
                paramTypeNames: null,
            },
        };
        render(<CompilationTimelineView events={[hostile]} selectedMethod={selectedMethod('m-hostile')}/>);

        const html = formatTooltip(capturedOption(), 5);

        expect(html).not.toContain('<script>');
        expect(html).not.toContain('<img');
        expect(html).toContain('&lt;img src=x onerror=');
        expect(html).toContain('Compile ID: &lt;script&gt;alert(1)&lt;/script&gt;');
    });

    it('shows a recorded-empty state for an empty session', () => {
        render(<CompilationTimelineView events={[]}/>);

        expect(screen.getByText('No compilation events recorded for this session.')).toBeTruthy();
        expect(chart.setOption).not.toHaveBeenCalled();
    });
});
