import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {describe, expect, it} from 'vitest';
import {
    UNCOMMON_TRAP_CARD_CLASS,
    UNCOMMON_TRAP_CARD_HOVER_CLASS,
    UNCOMMON_TRAP_COUNT_CLASS,
    UNCOMMON_TRAP_HEADER_CLASS,
    UNCOMMON_TRAP_INDEX_CLASS,
} from '@/lib/colors/uncommon-trap-colors.ts';

const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf8');

function parseBlockVars(css: string, selector: string): Map<string, string> {
    const start = css.indexOf(`${selector} {`);
    if (start < 0) throw new Error(`CSS block ${selector} not found`);
    const end = css.indexOf('\n}', start);
    const vars = new Map<string, string>();
    for (const m of css.slice(start, end).matchAll(/(--[\w-]+)\s*:\s*([^;]+);/g)) {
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

function parseOklch(value: string): { srgb: [number, number, number]; alpha: number } {
    const m = value.match(/^oklch\(\s*([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+%?)\s*)?\)$/);
    if (!m) throw new Error(`not an oklch color: ${value}`);
    let alpha = 1;
    if (m[4] !== undefined) {
        const raw = m[4];
        const percent = raw.endsWith('%');
        const numeric = percent ? raw.slice(0, -1) : raw;
        alpha = parseFloat(numeric) / (percent ? 100 : 1);
    }
    return {srgb: oklchToSrgb(+m[1], +m[2], +m[3]), alpha};
}

function luminance(srgb: [number, number, number]): number {
    const lin = srgb.map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
    return 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2];
}

function contrast(l1: number, l2: number): number {
    const [hi, lo] = l1 >= l2 ? [l1, l2] : [l2, l1];
    return (hi + 0.05) / (lo + 0.05);
}

function composite(fg: [number, number, number], alpha: number, bg: [number, number, number]): [number, number, number] {
    return [
        fg[0] * alpha + bg[0] * (1 - alpha),
        fg[1] * alpha + bg[1] * (1 - alpha),
        fg[2] * alpha + bg[2] * (1 - alpha),
    ];
}

/**
 * Badge text sits on a tinted badge background, which may itself sit on a
 * tinted header over the card. We composite all layers to get the actual
 * rendered background color.
 */
function badgeBackgroundLuminance(
    vars: Map<string, string>,
    badgeAlpha: number,
    headerAlpha: number,
    surface: 'card' | 'background',
): number {
    const trap = parseOklch(resolveVar(vars, '--uncommon-trap')).srgb;
    const base = parseOklch(resolveVar(vars, surface === 'card' ? '--card' : '--background')).srgb;

    // Header tint over the base surface (if any)
    const headerBg = headerAlpha > 0 ? composite(trap, headerAlpha, base) : base;
    // Badge tint over the header (or base)
    const badgeBg = composite(trap, badgeAlpha, headerBg);
    return luminance(badgeBg);
}

describe('uncommon-trap token', () => {
    it('is defined in both light and dark theme blocks', () => {
        for (const selector of [':root', '.dark']) {
            const vars = parseBlockVars(css, selector);
            expect(vars.has('--uncommon-trap'), `${selector} is missing --uncommon-trap`).toBe(true);
        }
    });

    it('is exposed through @theme inline', () => {
        const start = css.indexOf('@theme inline');
        const body = css.slice(start, css.indexOf('}', start));
        expect(body).toContain('--color-uncommon-trap: var(--uncommon-trap)');
    });

    it('uses a coral-red hue distinct from destructive, warning, and compiler hues', () => {
        for (const vars of Object.values(themes)) {
            const trap = resolveVar(vars, '--uncommon-trap');
            const m = trap.match(/^oklch\(\s*[\d.]+\s+[\d.]+\s+([\d.]+)\s*\)$/);
            expect(m, `uncommon-trap should be a plain oklch color: ${trap}`).not.toBeNull();
            const hue = +m![1];
            // Coral-red range: 10-20°, distinct from destructive (~27°), warning (75°),
            // and all compiler families (125-335°).
            expect(hue).toBeGreaterThanOrEqual(10);
            expect(hue).toBeLessThanOrEqual(20);
        }
    });
});

describe('uncommon-trap badge contrast', () => {
    // Badge opacity from UNCOMMON_TRAP_INDEX_CLASS / UNCOMMON_TRAP_COUNT_CLASS
    const BADGE_ALPHA = 0.12;
    // Header opacity from UNCOMMON_TRAP_HEADER_CLASS
    const HEADER_ALPHA = 0.06;

    it('badge classes use the expected opacity', () => {
        expect(UNCOMMON_TRAP_INDEX_CLASS).toContain('bg-uncommon-trap/12');
        expect(UNCOMMON_TRAP_COUNT_CLASS).toContain('bg-uncommon-trap/12');
        expect(UNCOMMON_TRAP_HEADER_CLASS).toContain('bg-uncommon-trap/6');
    });

    it('badge text >= 4.5:1 on card surface in both themes', () => {
        for (const [themeName, vars] of Object.entries(themes)) {
            const textLum = luminance(parseOklch(resolveVar(vars, '--uncommon-trap')).srgb);
            const bgLum = badgeBackgroundLuminance(vars, BADGE_ALPHA, 0, 'card');
            const ratio = contrast(textLum, bgLum);
            expect(ratio, `${themeName}: badge text on card = ${ratio.toFixed(2)}:1 (min 4.5)`).toBeGreaterThanOrEqual(4.5);
        }
    });

    it('badge text >= 4.5:1 on stacked header over card in both themes', () => {
        for (const [themeName, vars] of Object.entries(themes)) {
            const textLum = luminance(parseOklch(resolveVar(vars, '--uncommon-trap')).srgb);
            const bgLum = badgeBackgroundLuminance(vars, BADGE_ALPHA, HEADER_ALPHA, 'card');
            const ratio = contrast(textLum, bgLum);
            expect(
                ratio,
                `${themeName}: badge text on header over card = ${ratio.toFixed(2)}:1 (min 4.5)`,
            ).toBeGreaterThanOrEqual(4.5);
        }
    });

    it('badge text >= 4.5:1 on background surface in both themes', () => {
        for (const [themeName, vars] of Object.entries(themes)) {
            const textLum = luminance(parseOklch(resolveVar(vars, '--uncommon-trap')).srgb);
            const bgLum = badgeBackgroundLuminance(vars, BADGE_ALPHA, 0, 'background');
            const ratio = contrast(textLum, bgLum);
            expect(ratio, `${themeName}: badge text on background = ${ratio.toFixed(2)}:1 (min 4.5)`).toBeGreaterThanOrEqual(4.5);
        }
    });
});

describe('uncommon-trap card and hover styling', () => {
    it('card border is visually distinguishable from the card surface', () => {
        for (const [themeName, vars] of Object.entries(themes)) {
            const trap = parseOklch(resolveVar(vars, '--uncommon-trap')).srgb;
            const card = parseOklch(resolveVar(vars, '--card')).srgb;
            // Card border at 60% opacity
            const border = composite(trap, 0.60, card);
            const ratio = contrast(luminance(border), luminance(card));
            expect(
                ratio,
                `${themeName}: card border/60 vs card = ${ratio.toFixed(2)}:1 (min 1.5 for visible boundary)`,
            ).toBeGreaterThanOrEqual(1.5);
        }
    });

    it('hover border is more prominent than default border', () => {
        for (const [themeName, vars] of Object.entries(themes)) {
            const trap = parseOklch(resolveVar(vars, '--uncommon-trap')).srgb;
            const card = parseOklch(resolveVar(vars, '--card')).srgb;
            const defaultBorder = composite(trap, 0.60, card);
            const hoverBorder = composite(trap, 0.70, card);
            const defaultRatio = contrast(luminance(defaultBorder), luminance(card));
            const hoverRatio = contrast(luminance(hoverBorder), luminance(card));
            expect(
                hoverRatio,
                `${themeName}: hover border should be more prominent than default`,
            ).toBeGreaterThan(defaultRatio);
        }
    });

    it('card and hover classes use the expected opacity values', () => {
        expect(UNCOMMON_TRAP_CARD_CLASS).toContain('border-uncommon-trap/60');
        expect(UNCOMMON_TRAP_CARD_HOVER_CLASS).toContain('hover:border-uncommon-trap/70');
    });
});
