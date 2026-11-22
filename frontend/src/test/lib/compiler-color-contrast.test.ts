// @ts-expect-error node:fs is deliberately outside the app tsconfig (browser
// first); this test runs in node and must read the shipped stylesheet
// verbatim — the CSS pipeline makes ?raw imports of stylesheets resolve empty.
import {readFileSync} from 'node:fs';
// @ts-expect-error same as above for node:path
import {resolve} from 'node:path';
import {describe, expect, it} from 'vitest';
import {classificationBadge, classificationEvent, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import type {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import type {Compiler} from '@/lib/api/types/compiler.ts';
import {Level} from '@/lib/api/types/level.ts';

const css = readFileSync(
    // @ts-expect-error node's process global is outside the app tsconfig
    resolve(process.cwd(), 'src/index.css'),
    'utf8',
);

/**
 * Reproducible WCAG 2.2 AA validation for the classification color system.
 *
 * Unlike the mapping tests (which only pin class names), this test reads
 * the ACTUAL token values from `src/index.css` — the same declarations the
 * browser receives — resolves the `var()` chains, converts OKLCH through
 * the CSS Color 4 pipeline to sRGB relative luminance, alpha-composites
 * the tint pills the way the browser composites `color-mix(... transparent)`
 * (premultiplied: identical to alpha compositing of the token color), and
 * asserts:
 *
 * - >= 4.5:1 for badge text on every surface a pill can sit on
 *   (card, zebra muted/35, hover accent/60, muted/50 band, page background)
 *   in BOTH themes, with text measured on its own tint pill;
 * - >= 3:1 for solid distribution/event fills against track surfaces
 *   (WCAG 1.4.11 non-text);
 * - >= 3:1 for outline boundaries (hollow pills and events).
 *
 * The classes under test come from the mapping module itself, so a mapping
 * change that introduces a failing combination breaks this test. The
 * token-level model was confirmed against computed values rendered by
 * Chromium (color-mix with transparent resolves premultiplied, so the
 * composited numbers match what the browser paints).
 */

function parseBlockVars(css: string, selector: string): Map<string, string> {
    const start = css.indexOf(`${selector} {`);
    if (start < 0) throw new Error(`CSS block ${selector} not found`);
    const end = css.indexOf('\n}', start);
    const body = css.slice(start, end);
    const vars = new Map<string, string>();
    for (const m of body.matchAll(/(--[\w-]+)\s*:\s*([^;]+);/g)) {
        vars.set(m[1], m[2].trim());
    }
    return vars;
}

const rootVars = parseBlockVars(css, ':root');
const darkOverrides = parseBlockVars(css, '.dark');

const themes = {
    light: rootVars,
    dark: new Map([...rootVars, ...darkOverrides]),
};

function resolveVar(vars: Map<string, string>, name: string, depth = 0): string {
    if (depth > 8) throw new Error(`var() cycle at ${name}`);
    const value = vars.get(name);
    if (value === undefined) throw new Error(`missing token ${name}`);
    return value.replace(/var\((--[\w-]+)\)/g, (_, ref) => resolveVar(vars, ref, depth + 1));
}

function parseOklch(value: string): { srgb: [number, number, number]; alpha: number } {
    const m = value.match(/^oklch\(\s*([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+%?)\s*)?\)$/);
    if (!m) throw new Error(`not an oklch color: ${value}`);
    let alpha = 1;
    if (m[4] !== undefined) {
        const raw = m[4];
        const percent = raw.endsWith('%');
        const numeric = percent ? raw.slice(0, -1) : raw;

        if (!/^\d*\.?\d+$/.test(numeric)) throw new Error(`malformed alpha in: ${value}`);
        alpha = parseFloat(numeric) / (percent ? 100 : 1);
        if (!(alpha >= 0 && alpha <= 1)) throw new Error(`alpha out of range in: ${value}`);
    }
    return { srgb: oklchToSrgb(+m[1], +m[2], +m[3]), alpha };
}

function oklchToSrgb(L: number, C: number, H: number): [number, number, number] {
    const d = Math.PI / 180;
    const a = C * Math.cos(H * d);
    const b = C * Math.sin(H * d);
    const lms = [
        [1, 0.3963377774, 0.2158037573],
        [1, -0.1055613458, -0.0638541728],
        [1, -0.0894841775, -1.2914855480],
    ].map((r) => (r[0] * L + r[1] * a + r[2] * b) ** 3);
    const lin = [
        [4.0767416621, -3.3077115913, 0.2309699292],
        [-1.2684380046, 2.6097574011, -0.3413193965],
        [-0.0041960863, -0.7034186147, 1.7076147010],
    ].map((r) => r[0] * lms[0] + r[1] * lms[1] + r[2] * lms[2]);
    return lin.map((x) => {
        const v = Math.min(Math.max(x, 0), 1);
        return v <= 0.0031308 ? 12.92 * v : 1.055 * v ** (1 / 2.4) - 0.055;
    }) as [number, number, number];
}

function luminance(srgb: [number, number, number]): number {
    const lin = srgb.map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
    return 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2];
}

function contrast(a: number, b: number): number {
    const [hi, lo] = a >= b ? [a, b] : [b, a];
    return (hi + 0.05) / (lo + 0.05);
}

/** Composites a stack of layers bottom-up (each layer carries its own alpha) and returns the luminance. */
function stackLuminance(layers: Array<{ srgb: [number, number, number]; alpha: number }>): number {
    let acc = layers[0].srgb;
    for (let i = 1; i < layers.length; i++) {
        const top = layers[i];
        acc = acc.map((c, j) => top.srgb[j] * top.alpha + c * (1 - top.alpha)) as [number, number, number];
    }
    return luminance(acc);
}

type ParsedClass = {
    bg: { cssVar: string; alpha: number } | null;
    text: string | null;
    border: string | null;
};

function parseClasses(className: string): ParsedClass {
    const out: ParsedClass = {bg: null, text: null, border: null};
    for (const cls of className.split(/\s+/)) {
        const m = cls.match(/^(bg|text|border)-([a-z0-9-]+?)(?:\/(\d+))?$/);
        if (!m) continue;
        const [, kind, token, alpha] = m;
        const cssVar = `--${token}`;
        if (!themes.light.has(cssVar) && !themes.dark.has(cssVar)) {
            throw new Error(`class ${cls} does not map to a token in index.css`);
        }
        if (kind === 'bg') out.bg = {cssVar, alpha: alpha === undefined ? 1 : Number(alpha) / 100};
        if (kind === 'text') out.text = cssVar;
        if (kind === 'border') out.border = cssVar;
    }
    return out;
}

function surfaceStack(vars: Map<string, string>, surface: 'card' | 'background' | 'zebra' | 'hover' | 'band') {
    const card = parseOklch(resolveVar(vars, '--card'));
    const background = parseOklch(resolveVar(vars, '--background'));
    switch (surface) {
        case 'card':
            return [card];
        case 'background':
            return [background];
        case 'zebra':
            return [card, {...parseOklch(resolveVar(vars, '--muted')), alpha: 0.35}];
        case 'hover':
            return [card, {...parseOklch(resolveVar(vars, '--accent')), alpha: 0.6}];
        case 'band':
            return [card, {...parseOklch(resolveVar(vars, '--muted')), alpha: 0.5}];
    }
}

const ALL_SURFACES = ['card', 'background', 'zebra', 'hover', 'band'] as const;

// Every classification the UI can currently render, through the mapping the
// components actually call.
const BADGE_INPUTS: Array<[Compiler | null, CompilationKind | null]> = [
    ['C1', null], ['C2', null],
    ['C1', 'OSR'], ['C2', 'OSR'],
    [null, 'C2N'], [null, 'C2I'], [null, 'CONTINUATION_NATIVE'],
    [null, 'AOT'], [null, 'AOT_PRELOAD'],
    [null, 'UNLOADED'], [null, 'UNKNOWN'], ['C1', 'UNKNOWN'],
    ['STALE_TASK', null],
    [null, null],
];

const EVENT_INPUTS: Array<[Compiler | null, CompilationKind | null]> = [
    ['C1', null], ['C2', null],
    ['C1', 'OSR'], ['C2', 'OSR'],
    [null, 'C2N'], [null, 'C2I'], [null, 'CONTINUATION_NATIVE'],
    [null, 'AOT'], [null, 'AOT_PRELOAD'],
    [null, 'UNLOADED'], [null, 'UNKNOWN'],
    ['STALE_TASK', null],
    [null, null],
];

const badgeClassNames = new Set<string>([
    ...BADGE_INPUTS.map(([compiler, kind]) => classificationBadge(compiler, kind).className),
    kindBadge('OSR').className,
    kindBadge('OSR', 'C1').className,
    kindBadge('OSR', 'C2').className,
    ...[Level.LEVEL_0, Level.LEVEL_1, Level.LEVEL_2, Level.LEVEL_3, Level.LEVEL_4]
        .map((level) => levelBadge(level).className),
]);

const eventClassNames = new Set<string>(
    EVENT_INPUTS.map(([compiler, kind]) => classificationEvent(compiler, kind).className),
);

function formatFailure(theme: string, surface: string, className: string, ratio: number, min: number): string {
    return `${theme}/${surface}: "${className}" = ${ratio.toFixed(2)} (min ${min})`;
}

describe('classification contrast, validated against index.css tokens', () => {
    for (const [themeName, vars] of Object.entries(themes)) {
        it(`badge text keeps >= 4.5:1 on every surface in the ${themeName} theme`, () => {
            const failures: string[] = [];
            for (const className of badgeClassNames) {
                const {bg, text} = parseClasses(className);
                if (!bg || !text) {
                    // Outline chips have no fill: their text sits directly on
                    // the surface, still covered by this check.
                    if (!text) throw new Error(`no text color class in "${className}"`);
                }
                const textSrgb = parseOklch(resolveVar(vars, text!)).srgb;
                for (const surface of ALL_SURFACES) {
                    const stack = surfaceStack(vars, surface);
                    if (bg && bg.alpha > 0) stack.push({...parseOklch(resolveVar(vars, bg.cssVar)), alpha: bg.alpha});
                    const ratio = contrast(luminance(textSrgb), stackLuminance(stack));
                    if (ratio < 4.5) failures.push(formatFailure(themeName, surface, className, ratio, 4.5));
                }
            }
            expect(failures, failures.join('\n')).toEqual([]);
        });
    }

    for (const [themeName, vars] of Object.entries(themes)) {
        it(`solid event fills keep >= 3:1 against track surfaces in the ${themeName} theme`, () => {
            const failures: string[] = [];
            for (const className of eventClassNames) {
                const {bg} = parseClasses(className);
                if (!bg || bg.alpha !== 1) continue; // hollow events checked as boundaries below
                const fill = parseOklch(resolveVar(vars, bg.cssVar)).srgb;
                for (const surface of ['card', 'background', 'band'] as const) {
                    const ratio = contrast(
                        luminance(fill),
                        stackLuminance(surfaceStack(vars, surface)),
                    );
                    if (ratio < 3) failures.push(formatFailure(themeName, surface, className, ratio, 3));
                }
            }
            expect(failures, failures.join('\n')).toEqual([]);
        });
    }

    for (const [themeName, vars] of Object.entries(themes)) {
        it(`outline boundaries keep >= 3:1 against their surface in the ${themeName} theme`, () => {
            const failures: string[] = [];
            const outlineClasses = new Set<string>([
                ...[...badgeClassNames].filter((c) => c.startsWith('border ')),
                ...[...eventClassNames].filter((c) => c.startsWith('border ')),
            ]);
            for (const className of outlineClasses) {
                const {border, bg} = parseClasses(className);
                if (!border) throw new Error(`no border color class in "${className}"`);
                const borderSrgb = parseOklch(resolveVar(vars, border)).srgb;
                for (const surface of ALL_SURFACES) {
                    const stack = surfaceStack(vars, surface);
                    if (bg && bg.alpha > 0) stack.push({...parseOklch(resolveVar(vars, bg.cssVar)), alpha: bg.alpha});
                    const ratio = contrast(luminance(borderSrgb), stackLuminance(stack));
                    if (ratio < 3) failures.push(formatFailure(themeName, surface, className, ratio, 3));
                }
            }
            expect(outlineClasses.size, 'expected at least the neutral and stub outlines').toBeGreaterThan(0);
            expect(failures, failures.join('\n')).toEqual([]);
        });
    }
});

/**
 * Focused tests for the alpha part of the token parser. These feed directly
 * into the compositing math above, so a misread alpha (e.g. reading `12%` as
 * 12 instead of 0.12) would silently corrupt every contrast number computed
 * from a percentage-alpha token.
 */
describe('parseOklch alpha handling', () => {
    it('reads a decimal alpha as a fraction', () => {
        expect(parseOklch('oklch(0.5 0.1 240 / 0.12)').alpha).toBe(0.12);
    });

    it('normalizes a percentage alpha to a fraction', () => {
        expect(parseOklch('oklch(0.5 0.1 240 / 12%)').alpha).toBe(0.12);
    });

    it('defaults an omitted alpha to fully opaque', () => {
        expect(parseOklch('oklch(0.5 0.1 240)').alpha).toBe(1);
    });

    it('keeps the color channels untouched while parsing the alpha', () => {
        const withAlpha = parseOklch('oklch(0.5 0.1 240 / 12%)');
        const opaque = parseOklch('oklch(0.5 0.1 240)');
        expect(withAlpha.srgb).toEqual(opaque.srgb);
    });

    it('rejects malformed and out-of-range alphas instead of misreading them', () => {
        expect(() => parseOklch('oklch(0.5 0.1 240 / 1.2.3)')).toThrow(/malformed alpha/);
        expect(() => parseOklch('oklch(0.5 0.1 240 / 120%)')).toThrow(/alpha out of range/);
        expect(() => parseOklch('oklch(0.5 0.1 240 / 1.5)')).toThrow(/alpha out of range/);
        // A negative sign is not part of the alpha grammar at all.
        expect(() => parseOklch('oklch(0.5 0.1 240 / -0.1)')).toThrow();
        expect(() => parseOklch('oklch(0.5 0.1 240 / abc)')).toThrow();
    });
});

describe('method-signature token contrast', () => {
    const SIG_TOKENS: Record<string, string> = {
        'sig-method': '--sig-method',
        'sig-type': '--sig-type',
        'sig-class': '--sig-class',
    };

    it('keeps every signature token >= 4.5:1 on every surface in both themes', () => {
        const failures: string[] = [];
        for (const [themeName, vars] of Object.entries(themes)) {
            for (const [label, token] of Object.entries(SIG_TOKENS)) {
                const text = parseOklch(resolveVar(vars, token)).srgb;
                for (const surface of ALL_SURFACES) {
                    const ratio = contrast(luminance(text), stackLuminance(surfaceStack(vars, surface)));
                    if (ratio < 4.5) failures.push(formatFailure(themeName, surface, `text-${label}`, ratio, 4.5));
                }
            }
        }
        expect(failures, failures.join('\n')).toEqual([]);
    });

    it('keeps the method name neutral instead of a classification hue', () => {
        for (const vars of Object.values(themes)) {
            const m = resolveVar(vars, '--sig-method').match(/^oklch\(\s*([\d.]+)\s+([\d.]+)\s+([\d.]+)\s*\)$/);

            expect(m, '--sig-method must be a plain oklch value').not.toBeNull();
            expect(Number(m![2]), 'sig-method chroma must stay neutral (<= 0.03)').toBeLessThanOrEqual(0.03);
        }
    });

    it('keeps the package line at full muted-foreground opacity (AA on hover rows)', () => {
        const failures: string[] = [];
        for (const [themeName, vars] of Object.entries(themes)) {
            const text = parseOklch(resolveVar(vars, '--muted-foreground')).srgb;
            for (const surface of ALL_SURFACES) {
                const ratio = contrast(luminance(text), stackLuminance(surfaceStack(vars, surface)));
                if (ratio < 4.5) failures.push(formatFailure(themeName, surface, 'package text', ratio, 4.5));
            }
        }
        expect(failures, failures.join('\n')).toEqual([]);
    });
});
