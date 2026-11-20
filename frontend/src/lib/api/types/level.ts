export const Level = {
    LEVEL_0: 'LEVEL_0',
    LEVEL_1: 'LEVEL_1',
    LEVEL_2: 'LEVEL_2',
    LEVEL_3: 'LEVEL_3',
    LEVEL_4: 'LEVEL_4',
} as const;

export type Level = (typeof Level)[keyof typeof Level];

export type LevelMeta = {
    label: string;
    abbrev: string;
};

export const LEVEL_META: Record<Level, LevelMeta> = {
    [Level.LEVEL_0]: {label: 'Level 0', abbrev: 'L0'},
    [Level.LEVEL_1]: {label: 'Level 1', abbrev: 'L1'},
    [Level.LEVEL_2]: {label: 'Level 2', abbrev: 'L2'},
    [Level.LEVEL_3]: {label: 'Level 3', abbrev: 'L3'},
    [Level.LEVEL_4]: {label: 'Level 4', abbrev: 'L4'},
};

export const LEVEL_LABELS = Object.fromEntries(
    Object.entries(LEVEL_META).map(([k, v]) => [k, v.label]),
) as Record<Level, string>;

export const LEVEL_ABBREV = Object.fromEntries(
    Object.entries(LEVEL_META).map(([k, v]) => [k, v.abbrev]),
) as Record<Level, string>;