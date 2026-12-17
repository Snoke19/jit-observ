import {graphic} from 'echarts/core';
import type {CustomSeriesRenderItemAPI, CustomSeriesRenderItemParams, CustomSeriesRenderItemReturn,} from 'echarts';
import type {ChartTheme} from '@/lib/chart-theme.ts';
import {
    BADGE_HEIGHT_PX,
    BADGE_RADIUS_PX,
    BADGE_TINT_ALPHA,
    BAR_HEIGHT_PX,
    LEVEL_BADGE_WIDTH_PX,
    MARKER_RADIUS_PX,
    MIN_BAR_WIDTH_PX,
    ROW_HEIGHT_PX,
    TABLE_COLUMNS,
    TABLE_WIDTH_PX,
    TIER_BADGE_WIDTH_PX,
} from './compile-timeline-chart.constants.ts';
import {
    TIMELINE_FAILED_MARKER_COLOR,
    TIMELINE_INSTALLED_MARKER_COLOR,
    TIMELINE_QUEUE_COLOR,
    type TimelineColor,
} from '@/lib/timeline-colors.ts';
import type {TimelineRowModel} from './compile-timeline-chart.model.ts';

function paintColor(theme: ChartTheme, paint: TimelineColor): string | undefined {
    return theme.token(paint.token, paint.alpha);
}

type GroupChildren = NonNullable<Extract<CustomSeriesRenderItemReturn, { type: 'group' }>['children']>;
type RenderItemChild = GroupChildren[number];
type ExecStyle = { fill: string | undefined; stroke?: string | undefined; lineWidth?: number };

type CoordRect = { x: number; y: number; width: number; height: number };

function isCoordRect(value: unknown): value is CoordRect {
    if (!value || typeof value !== 'object') return false;
    const rect = value as Record<string, unknown>;
    return typeof rect.x === 'number'
        && typeof rect.y === 'number'
        && typeof rect.width === 'number'
        && typeof rect.height === 'number';
}

/** Monospace font shorthand shared by every table-cell text node; `fontFamily` falls back to 'monospace'. */
function monoFont(fontFamily: string | undefined, size: number, weight?: number): string {
    return weight !== undefined
        ? `${weight} ${size}px ${fontFamily ?? 'monospace'}`
        : `${size}px ${fontFamily ?? 'monospace'}`;
}

interface RowGeometry {
    rowIndex: number;
    coordSys: CoordRect;
    api: CustomSeriesRenderItemAPI;
    centerY: number;
    rowTop: number;
    bandHeight: number;
    barY: number;
}

function computeRowGeometry(api: CustomSeriesRenderItemAPI, coordSys: CoordRect, rowIndex: number): RowGeometry {
    const sizeResult = api.size?.([0, 1]);
    const bandHeight = Array.isArray(sizeResult) ? sizeResult[1] : ROW_HEIGHT_PX;
    const centerY = api.coord([0, rowIndex])[1];

    return {
        rowIndex,
        coordSys,
        api,
        centerY,
        rowTop: centerY - bandHeight / 2,
        bandHeight,
        barY: centerY - BAR_HEIGHT_PX / 2,
    };
}

function buildRowBackgroundChildren(geom: RowGeometry,
                                    theme: ChartTheme,
                                    isSelected: boolean,
                                    isLastRow: boolean): RenderItemChild[] {
    const children: RenderItemChild[] = [
        {
            type: 'rect',
            shape: {
                x: 0,
                y: geom.rowTop,
                width: geom.coordSys.x + geom.coordSys.width,
                height: geom.bandHeight,
            },
            style: {
                fill: isSelected ? theme.token('--accent', 0.35) : 'transparent',
            },
            ...(isSelected
                ? {emphasisDisabled: true}
                : {emphasis: {style: {fill: theme.token('--muted', 0.3)}}}),
        },
    ];

    if (isSelected) {
        children.push({
            type: 'rect',
            silent: true,
            shape: {
                x: 0,
                y: geom.rowTop,
                width: TABLE_WIDTH_PX,
                height: geom.bandHeight,
            },
            style: {
                fill: theme.token('--accent'),
            },
        });
    }

    if (!isLastRow) {
        children.push({
            type: 'line',
            silent: true,
            shape: {
                x1: 0,
                y1: geom.rowTop + geom.bandHeight,
                x2: geom.coordSys.x + geom.coordSys.width,
                y2: geom.rowTop + geom.bandHeight,
            },
            style: {
                stroke: theme.border,
                lineWidth: 1,
                opacity: 0.7,
            },
        });
    }

    return children;
}

type TextCellProps = {
    x: number;
    centerY: number;
    text: string;
    fill: string | undefined;
    fontFamily: string | undefined;
    size?: number;
    weight?: number;
    align?: 'left' | 'center';
};

/** Shared renderer for a single text node vertically centered on the row (used by every plain-text table cell). */
function buildTextCellChild({
                                x,
                                centerY,
                                text,
                                fill,
                                fontFamily,
                                size = 12,
                                weight,
                                align
                            }: TextCellProps): RenderItemChild {
    return {
        type: 'text',
        silent: true,
        style: {
            x,
            y: centerY,
            text,
            fill,
            font: monoFont(fontFamily, size, weight),
            align,
            verticalAlign: 'middle',
        },
    };
}

function buildIdCellChild(row: TimelineRowModel, geom: RowGeometry, rowTextColor: string | undefined, fontFamily?: string): RenderItemChild {
    return buildTextCellChild({
        x: TABLE_COLUMNS.id,
        centerY: geom.centerY,
        text: row.compileId === null ? 'N/A' : `#${row.compileId}`,
        fill: rowTextColor,
        fontFamily,
        weight: 600,
    });
}

type BuildBadgeCellChildrenProps = {
    x: number;
    width: number;
    label: string | null;
    token: string | null;
    theme: ChartTheme;
    rowTextColor: string | undefined;
    mutedColor: string | undefined;
    fontFamily: string | undefined;
    centerY: number;
}

/** Shared renderer for the TIER and LVL columns: a colored pill badge, or a muted "N/A". */
function buildBadgeCellChildren(params: BuildBadgeCellChildrenProps): RenderItemChild[] {
    const {x, width, label, token, theme, rowTextColor, mutedColor, fontFamily, centerY} = params;

    if (!label || !token) {
        return [buildTextCellChild({x, centerY, text: 'N/A', fill: mutedColor, fontFamily})];
    }

    const badgeText = theme.token(token) ?? rowTextColor;
    const badgeFill = theme.token(token, BADGE_TINT_ALPHA) ?? 'transparent';

    return [
        {
            type: 'rect',
            silent: true,
            shape: {x, y: centerY - BADGE_HEIGHT_PX / 2, width, height: BADGE_HEIGHT_PX, r: BADGE_RADIUS_PX},
            style: {fill: badgeFill},
        },
        buildTextCellChild({
            x: x + width / 2,
            centerY,
            text: label,
            fill: badgeText,
            fontFamily,
            weight: 500,
            align: 'center',
        }),
    ];
}

function buildKindCellChild(row: TimelineRowModel,
                            geom: RowGeometry,
                            rowTextColor: string | undefined,
                            mutedColor: string | undefined,
                            fontFamily?: string): RenderItemChild {
    return buildTextCellChild({
        x: TABLE_COLUMNS.kind,
        centerY: geom.centerY,
        text: row.kindLabel ?? 'N/A',
        fill: row.kindLabel ? rowTextColor : mutedColor,
        fontFamily,
    });
}

type OutcomeDisplayReturn = {
    color: string | undefined;
    label: string
}

function outcomeDisplay(outcome: TimelineRowModel['outcome'], theme: ChartTheme): OutcomeDisplayReturn {
    switch (outcome) {
        case 'failed':
            return {
                color: paintColor(theme, TIMELINE_FAILED_MARKER_COLOR),
                label: 'Failed'
            };
        case 'installed':
            return {
                color: paintColor(theme, TIMELINE_INSTALLED_MARKER_COLOR),
                label: 'Installed'
            };
        default:
            return {
                color: theme.muted,
                label: 'Unknown'
            };
    }
}

function buildOutcomeChildren(row: TimelineRowModel, geom: RowGeometry, theme: ChartTheme): RenderItemChild[] {
    const {color, label} = outcomeDisplay(row.outcome, theme);

    return [
        {
            type: 'circle',
            silent: true,
            shape: {
                cx: TABLE_COLUMNS.outcome + 3,
                cy: geom.centerY,
                r: 3
            },
            style: {
                fill: color
            },
        },
        buildTextCellChild({
            x: TABLE_COLUMNS.outcome + 11,
            centerY: geom.centerY,
            text: label,
            fill: color,
            fontFamily: theme.fontFamily,
            weight: 500,
        }),
    ];
}

function computeCompileStartX(row: TimelineRowModel, geom: RowGeometry): number | null {
    if (row.compileStart === null || row.compileEnd === null) return null;
    return geom.api.coord([row.compileStart, geom.rowIndex])[0];
}

function computeExecStyle(row: TimelineRowModel, theme: ChartTheme): ExecStyle {
    const execColor = paintColor(theme, row.execPaint) ?? theme.text;
    return row.execPaint.outline
        ? {fill: theme.surface, stroke: execColor, lineWidth: 1}
        : {fill: execColor};
}

/** Clips a bar rect to the plot's coordinate bounds; returns null if the clip leaves nothing visible. */
function buildClippedBarChild(
    rect: CoordRect,
    coordSys: CoordRect,
    style: ExecStyle,
    radius: number | number[],
): RenderItemChild | null {
    const clipped = graphic.clipRectByRect(rect, coordSys);
    if (!clipped || clipped.width <= 0) return null;
    return {type: 'rect', silent: true, shape: {...clipped, r: radius}, style};
}

function buildQueueBarChild(row: TimelineRowModel,
                            geom: RowGeometry,
                            theme: ChartTheme,
                            compileStartX: number | null): RenderItemChild | null {
    if (row.queueStart === null || row.queueEnd === null) return null;

    const startX = geom.api.coord([row.queueStart, geom.rowIndex])[0];
    const endX = geom.api.coord([row.queueEnd, geom.rowIndex])[0];
    const rawWidth = endX - startX;

    let barX = startX;
    let barWidth = Math.max(rawWidth, MIN_BAR_WIDTH_PX);
    if (compileStartX !== null && rawWidth < MIN_BAR_WIDTH_PX) {
        const maxAvailable = Math.max(0, compileStartX - geom.coordSys.x);
        barWidth = Math.min(MIN_BAR_WIDTH_PX, maxAvailable);
        barX = compileStartX - barWidth;
    }

    const r = BAR_HEIGHT_PX / 2;
    const radius = compileStartX !== null ? [r, 0, 0, r] : r;

    return buildClippedBarChild(
        {x: barX, y: geom.barY, width: barWidth, height: BAR_HEIGHT_PX},
        geom.coordSys,
        {fill: paintColor(theme, TIMELINE_QUEUE_COLOR) ?? theme.muted},
        radius,
    );
}

function buildCompileBarChild(row: TimelineRowModel,
                              geom: RowGeometry,
                              execStyle: ExecStyle,
                              compileStartX: number | null): RenderItemChild | null {
    if (compileStartX === null || row.compileEnd === null) return null;

    const endX = geom.api.coord([row.compileEnd, geom.rowIndex])[0];
    const barWidth = Math.max(endX - compileStartX, MIN_BAR_WIDTH_PX);
    const hasQueue = row.queueStart !== null && row.queueEnd !== null;
    const r = BAR_HEIGHT_PX / 2;
    const radius = hasQueue ? [0, r, r, 0] : r;

    return buildClippedBarChild(
        {x: compileStartX, y: geom.barY, width: barWidth, height: BAR_HEIGHT_PX},
        geom.coordSys,
        execStyle,
        radius,
    );
}

function isWithinPlotBounds(cx: number, coordSys: CoordRect): boolean {
    return cx >= coordSys.x && cx <= coordSys.x + coordSys.width;
}

function buildOutcomeMarkerChild(
    row: TimelineRowModel,
    geom: RowGeometry,
    theme: ChartTheme,
    execStyle: ExecStyle,
): RenderItemChild | null {
    if (row.outcomeAt !== null) {
        const cx = geom.api.coord([row.outcomeAt, geom.rowIndex])[0];
        if (!isWithinPlotBounds(cx, geom.coordSys)) return null;

        if (row.outcome === 'failed') {
            return {
                type: 'polygon',
                silent: true,
                shape: {
                    points: [
                        [cx, geom.centerY - MARKER_RADIUS_PX],
                        [cx + MARKER_RADIUS_PX, geom.centerY],
                        [cx, geom.centerY + MARKER_RADIUS_PX],
                        [cx - MARKER_RADIUS_PX, geom.centerY],
                    ],
                },
                style: {fill: paintColor(theme, TIMELINE_FAILED_MARKER_COLOR)},
            };
        }
        if (row.outcome === 'installed') {
            return {
                type: 'circle',
                silent: true,
                shape: {cx, cy: geom.centerY, r: MARKER_RADIUS_PX},
                style: {fill: paintColor(theme, TIMELINE_INSTALLED_MARKER_COLOR)},
            };
        }
        return null;
    }

    if (row.fallbackAt !== null) {
        const cx = geom.api.coord([row.fallbackAt, geom.rowIndex])[0];
        if (!isWithinPlotBounds(cx, geom.coordSys)) return null;

        return {
            type: 'circle',
            silent: true,
            shape: {cx, cy: geom.centerY, r: MARKER_RADIUS_PX},
            style: execStyle,
        };
    }

    return null;
}

export interface RowRenderContext {
    theme: ChartTheme;
    rows: TimelineRowModel[];
    selectedAttemptKey?: string | null;
}

export function createRenderItem(ctx: RowRenderContext) {
    const {theme, rows, selectedAttemptKey} = ctx;

    return (params: CustomSeriesRenderItemParams, api: CustomSeriesRenderItemAPI): CustomSeriesRenderItemReturn => {
        const coordSys = params.coordSys;
        if (!isCoordRect(coordSys)) return null;

        const row = rows[params.dataIndex];
        if (!row) return null;

        const geom = computeRowGeometry(api, coordSys, params.dataIndex);
        const isSelected = Boolean(selectedAttemptKey && row.key === selectedAttemptKey);
        const rowTextColor = isSelected ? (theme.token('--accent-foreground') ?? theme.text) : theme.text;
        const compileStartX = computeCompileStartX(row, geom);
        const execStyle = computeExecStyle(row, theme);

        const children: RenderItemChild[] = [
            ...buildRowBackgroundChildren(geom, theme, isSelected, params.dataIndex === rows.length - 1),
            buildIdCellChild(row, geom, rowTextColor, theme.fontFamily),
            ...buildBadgeCellChildren({
                x: TABLE_COLUMNS.tier,
                width: TIER_BADGE_WIDTH_PX,
                label: row.compilerLabel,
                token: row.compilerToken,
                theme,
                rowTextColor,
                mutedColor: theme.muted,
                fontFamily: theme.fontFamily,
                centerY: geom.centerY,
            }),
            ...buildBadgeCellChildren({
                x: TABLE_COLUMNS.level,
                width: LEVEL_BADGE_WIDTH_PX,
                label: row.levelLabel,
                token: row.levelToken,
                theme,
                rowTextColor,
                mutedColor: theme.muted,
                fontFamily: theme.fontFamily,
                centerY: geom.centerY,
            }),
            buildKindCellChild(row, geom, rowTextColor, theme.muted, theme.fontFamily),
            ...buildOutcomeChildren(row, geom, theme),
        ];

        const queueBar = buildQueueBarChild(row, geom, theme, compileStartX);
        if (queueBar) children.push(queueBar);

        const compileBar = buildCompileBarChild(row, geom, execStyle, compileStartX);
        if (compileBar) children.push(compileBar);

        const marker = buildOutcomeMarkerChild(row, geom, theme, execStyle);
        if (marker) children.push(marker);

        return {type: 'group', children};
    };
}