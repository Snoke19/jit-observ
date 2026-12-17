export const TABLE_WIDTH_PX = 288;
export const ROW_HEIGHT_PX = 40;
export const RULER_HEIGHT_PX = 32;

export const BAR_HEIGHT_PX = 6;
export const MIN_BAR_WIDTH_PX = 3;
export const MARKER_RADIUS_PX = 4;
export const GRID_RIGHT_PX = 24;
export const GRID_BOTTOM_PX = 44;
export const ZOOM_SLIDER_HEIGHT_PX = 24;
export const ZOOM_SLIDER_BOTTOM_PX = 10;

export const BADGE_HEIGHT_PX = 20;
export const BADGE_RADIUS_PX = BADGE_HEIGHT_PX / 2;
export const BADGE_TINT_ALPHA = 0.1;
export const TIER_BADGE_WIDTH_PX = 36;
export const LEVEL_BADGE_WIDTH_PX = 32;

/** x-offsets of the left-hand "table" columns, shared by the header and every row. */
export const TABLE_COLUMNS = {
    id: 8,
    tier: 56,
    level: 104,
    kind: 148,
    outcome: 200,
} as const;

export const HEADER_COLUMN_LABELS: ReadonlyArray<{ x: number; text: string }> = [
    {x: TABLE_COLUMNS.id, text: 'ID'},
    {x: TABLE_COLUMNS.tier, text: 'TIER'},
    {x: TABLE_COLUMNS.level, text: 'LVL'},
    {x: TABLE_COLUMNS.kind, text: 'KIND'},
    {x: TABLE_COLUMNS.outcome, text: 'OUTCOME'},
];