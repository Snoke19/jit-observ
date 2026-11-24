// @ts-expect-error node:fs is deliberately outside the app tsconfig; needed
// here to verify the level tokens exist in both theme blocks of index.css.
import {readFileSync} from 'node:fs';
// @ts-expect-error same as above for node:path
import {resolve} from 'node:path';
import {describe, expect, it} from 'vitest';
import {levelBadge} from '@/lib/level-colors.ts';
import {classificationBadge} from '@/lib/compiler-colors.ts';
import {Level, LEVEL_META} from '@/lib/api/types/level.ts';

// @ts-expect-error node:fs is deliberately outside the app tsconfig; needed
// here to verify the level tokens exist in both theme blocks of index.css.
const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf8');

function themeVars(selector: string): Set<string> {
    const start = css.indexOf(`${selector} {`);
    const end = css.indexOf('\n}', start);
    const vars = new Set<string>();
    for (const m of css.slice(start, end).matchAll(/(--[\w-]+)\s*:/g)) vars.add(m[1]);
    return vars;
}

describe('levelBadge', () => {
    it('gives every compiled tier its own ladder rung', () => {
        expect(levelBadge(Level.LEVEL_1).className).toBe('bg-level-1/10 text-level-1');
        expect(levelBadge(Level.LEVEL_2).className).toBe('bg-level-2/10 text-level-2');
        expect(levelBadge(Level.LEVEL_3).className).toBe('bg-level-3/10 text-level-3');
        expect(levelBadge(Level.LEVEL_4).className).toBe('bg-level-4/10 text-level-4');
    });

    it('keeps LEVEL_0 a neutral ghost — the interpreter/stub rung has no compiler code', () => {
        expect(levelBadge(Level.LEVEL_0).className).toBe('bg-level-0/10 text-level-0');
        expect(levelBadge(Level.LEVEL_0).label).toBe('L0');
    });

    it('labels levels with the shared abbreviations and describes the tier semantics', () => {
        expect(levelBadge(Level.LEVEL_3).label).toBe('L3');
        expect(levelBadge(Level.LEVEL_0).title).toBe('Level 0 — interpreter / C2N wrapper');
        expect(levelBadge(Level.LEVEL_1).title).toBe('Level 1 — C1, compilation without profiling');
        expect(levelBadge(Level.LEVEL_2).title).toBe('Level 2 — C1, light profiling');
        expect(levelBadge(Level.LEVEL_3).title).toBe('Level 3 — C1, full profiling');
        expect(levelBadge(Level.LEVEL_4).title).toBe('Level 4 — C2, optimizing compilation');
    });

    it('falls back quietly for a missing level', () => {
        expect(levelBadge(null)).toEqual({
            className: 'bg-muted/50 text-muted-foreground',
            label: 'N/A',
            title: 'No compilation level recorded',
        });
    });

    it('falls back quietly for an unrecognized level value', () => {
        const bogus = 'LEVEL_9' as Level;
        expect(levelBadge(bogus)).toEqual(levelBadge(null));
    });

    it('does not treat inherited properties as valid Level values', () => {
        expect(levelBadge('toString' as Level)).toEqual(levelBadge(null));
        expect(levelBadge('constructor' as Level)).toEqual(levelBadge(null));
        expect(levelBadge('toString' as Level).className).toBe('bg-muted/50 text-muted-foreground');
    });

    it('resolves every valid Level value to its pinned mapping', () => {
        const expected: Record<Level, string> = {
            LEVEL_0: 'bg-level-0/10 text-level-0',
            LEVEL_1: 'bg-level-1/10 text-level-1',
            LEVEL_2: 'bg-level-2/10 text-level-2',
            LEVEL_3: 'bg-level-3/10 text-level-3',
            LEVEL_4: 'bg-level-4/10 text-level-4',
        };
        for (const level of Object.values(Level)) {
            expect(levelBadge(level).className, level).toBe(expected[level]);
            expect(levelBadge(level).label, level).toBe(LEVEL_META[level].abbrev);
        }
    });

    it('never reuses compiler classification styles', () => {
        for (const level of [Level.LEVEL_0, Level.LEVEL_1, Level.LEVEL_2, Level.LEVEL_3, Level.LEVEL_4]) {
            const {className} = levelBadge(level);
            expect(className).toContain('level-');
            expect(className).not.toContain('compiler-');
        }
    });

    it('keeps the level rungs distinct from every compiler family treatment', () => {
        const compilerClasses = new Set<string>();
        for (const compiler of ['C1', 'C2', 'STALE_TASK'] as const) {
            compilerClasses.add(classificationBadge(compiler, null).className);
        }
        for (const level of [Level.LEVEL_1, Level.LEVEL_2, Level.LEVEL_3, Level.LEVEL_4]) {
            expect(compilerClasses.has(levelBadge(level).className)).toBe(false);
        }
    });

    it('shares only the documented neutral fallback with the compiler system', () => {
        expect(levelBadge(null).className).toBe(classificationBadge(null, null).className);
        expect(levelBadge(Level.LEVEL_1).className).not.toBe(classificationBadge('C1', null).className);
    });
});

describe('level tokens', () => {
    it('defines all five level tokens in the light and dark theme blocks', () => {
        expect(themeVars(':root').has('--level-hue-tier')).toBe(true);
        for (const selector of [':root', '.dark']) {
            const vars = themeVars(selector);
            for (const token of ['--level-0', '--level-1', '--level-2', '--level-3', '--level-4']) {
                expect(vars.has(token), `${selector} is missing ${token}`).toBe(true);
            }
        }
    });

    it('keeps the ladder hue shared by all four compiled tiers in both themes', () => {
        for (const selector of [':root', '.dark']) {
            const start = css.indexOf(`${selector} {`);
            const body = css.slice(start, css.indexOf('\n}', start));
            for (const rung of ['--level-1', '--level-2', '--level-3', '--level-4']) {
                const line = body.split('\n').find((l: string) => l.trim().startsWith(`${rung}:`));
                expect(line, `missing ${rung}`).toBeDefined();
                expect(line).toContain('var(--level-hue-tier)');
            }
        }
    });
});
