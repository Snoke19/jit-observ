import type {Level} from '@/lib/api/types/level.ts';
import {LEVEL_META} from '@/lib/api/types/level.ts';

export type LevelBadge = {
    className: string;
    label: string;
    title: string;
};

const LEVEL_TITLES: Record<Level, string> = {
    LEVEL_0: 'Level 0 — interpreter / C2N wrapper',
    LEVEL_1: 'Level 1 — C1, compilation without profiling',
    LEVEL_2: 'Level 2 — C1, light profiling',
    LEVEL_3: 'Level 3 — C1, full profiling',
    LEVEL_4: 'Level 4 — C2, optimizing compilation',
};

const LEVEL_CLASSES: Record<Level, string> = {
    LEVEL_0: 'bg-level-0/10 text-level-0',
    LEVEL_1: 'bg-level-1/15 text-level-1',
    LEVEL_2: 'bg-level-2/15 text-level-2',
    LEVEL_3: 'bg-level-3/15 text-level-3',
    LEVEL_4: 'bg-level-4/15 text-level-4',
};

const FALLBACK: LevelBadge = {
    className: 'bg-muted/50 text-muted-foreground',
    label: 'N/A',
    title: 'No compilation level recorded',
};

export function levelBadge(level: Level | null): LevelBadge {
    if (level === null || !Object.hasOwn(LEVEL_CLASSES, level)) {
        return FALLBACK;
    }

    return {
        className: LEVEL_CLASSES[level],
        label: LEVEL_META[level].abbrev,
        title: LEVEL_TITLES[level],
    };
}