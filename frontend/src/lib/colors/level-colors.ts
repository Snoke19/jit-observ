import type {Level} from '@/lib/api/types/level.ts';
import {LEVEL_META} from '@/lib/api/types/level.ts';

/**
 * Central color mapping for compilation-level classification.
 *
 * Level is a different dimension from the compiler classification (see
 * `src/lib/compiler-colors.ts`): it is the HotSpot tiered-compilation
 * ladder, an ORDERED progression — level 0 is interpreted execution or
 * runtime-stub code (no optimizing-compiler code, per the backend `Level`
 * enum), levels 1-3 are the C1 rungs with growing profiling, and level 4 is
 * the C2 rung. Because the dimension is ordered, the four compiled tiers
 * share ONE hue with a lightness rung per tier (lighter = earlier tier)
 * instead of four unrelated colors — a sequential encoding that says
 * "position on the ladder" and nothing else. It never encodes compiler
 * identity (a C1 compilation and a C2 compilation get different compiler
 * hues; their level chips get different rungs of the same hue).
 *
 * The tier hue (290° violet) was chosen against the occupied corridors: its
 * nearest neighbors are the stub family (275°) and chart-2 (305°), neither
 * of which ever renders next to a level chip in the UI (stub compilations
 * report no level, and the charts live in the parser report), while the
 * level chips that DO share a row with compiler badges sit 75° (L1-3 next
 * to C1) and 45° (L4 next to C2) away.
 *
 * Level chips use the same filled-tint grammar as the compiler badges
 * (`bg-level-N/10 text-level-N`), so the two systems read as one visual
 * language; the dimensions stay separate through hue distance (75°/45°
 * from the C1/C2 hues level chips share rows with) and through the
 * lightness ladder — a level chip never carries a compiler-family color
 * and a compiler badge never carries the tier hue.
 *
 * LEVEL_0 is deliberately neutral: as the interpreter/stub rung it has no
 * optimizing-compiler code, so it gets its own gray pair instead of a
 * family hue. The tokens are distinct from the muted-foreground grays the
 * UNKNOWN classification uses. A missing or unrecognized level falls back
 * to the same quiet muted pill the unclassified compiler entries use — the
 * shared "no classification" neutral, deliberately identical.
 *
 * All colors come from the `--level-*` tokens in `src/index.css` and are
 * verified >= 4.5:1 on every surface the chips can sit on — with text
 * measured on its own tint pill — in both themes, by
 * `src/test/lib/compiler-color-contrast.test.ts` (same machinery as the
 * compiler colors).
 */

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
    LEVEL_1: 'bg-level-1/10 text-level-1',
    LEVEL_2: 'bg-level-2/10 text-level-2',
    LEVEL_3: 'bg-level-3/10 text-level-3',
    LEVEL_4: 'bg-level-4/10 text-level-4',
};

/**
 * CSS custom properties (`src/index.css`) backing each tier's color. Used by
 * non-DOM renderers (such as ECharts `renderItem`) that cannot consume
 * Tailwind utility classes and resolve colors via `chartTheme().token(...)`.
 */
const LEVEL_TOKENS: Record<Level, string> = {
    LEVEL_0: '--level-0',
    LEVEL_1: '--level-1',
    LEVEL_2: '--level-2',
    LEVEL_3: '--level-3',
    LEVEL_4: '--level-4',
};

const FALLBACK: LevelBadge = {
    className: 'bg-muted/50 text-muted-foreground',
    label: 'N/A',
    title: 'No compilation level recorded',
};

export function levelBadge(level: Level | null): LevelBadge {
    if (level !== null && Object.hasOwn(LEVEL_CLASSES, level)) {
        return {
            className: LEVEL_CLASSES[level],
            label: LEVEL_META[level].abbrev,
            title: LEVEL_TITLES[level],
        };
    }
    return FALLBACK;
}

/** Returns the `--level-*` CSS custom property for `level`, or `null` when absent. */
export function levelToken(level: Level | null): string | null {
    return level !== null && Object.hasOwn(LEVEL_TOKENS, level) ? LEVEL_TOKENS[level] : null;
}
