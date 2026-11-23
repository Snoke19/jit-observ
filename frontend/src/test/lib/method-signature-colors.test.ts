// @ts-expect-error node:fs is deliberately outside the app tsconfig (browser
// first); this test runs in node and must read the shipped stylesheet
// verbatim — the CSS pipeline makes ?raw imports of stylesheets resolve empty.
import {readFileSync} from 'node:fs';
// @ts-expect-error same as above for node:path
import {resolve} from 'node:path';
import {describe, expect, it} from 'vitest';
import {methodSignatureClass, type MethodSignaturePart} from '@/lib/method-signature-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {Level} from '@/lib/api/types/level.ts';

const css = readFileSync(
    // @ts-expect-error node's process global is outside the app tsconfig
    resolve(process.cwd(), 'src/index.css'),
    'utf8',
);

/**
 * Reproducible validation for the method-signature styling system.
 *
 * A signature is code syntax, not a classification: every part must be
 * neutral (the method name near-zero chroma, the rest derived from the
 * foreground/muted-foreground design language), no part may carry
 * compiler- or level-family classes, and the whole hierarchy must hold —
 * method ink is the strongest, types/class are secondary, package and
 * punctuation are muted. Text contrast is checked >= 4.5:1 against every
 * surface the signature can sit on (card, zebra muted/35, hover accent/60,
 * muted/50 band, page background) in BOTH themes, using the same CSS Color 4
 * pipeline as the classification contrast tests.
 */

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

function parseOklch(value: string): { srgb: [number, number, number]; chroma: number } {
    const m = value.match(/^oklch\(\s*([\d.]+)\s+([\d.]+)\s+([\d.]+)\s*\)$/);
    if (!m) throw new Error(`not a plain oklch color: ${value}`);
    return {srgb: oklchToSrgb(+m[1], +m[2], +m[3]), chroma: +m[2]};
}

function luminance(srgb: [number, number, number]): number {
    const lin = srgb.map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
    return 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2];
}

function contrast(a: number, b: number): number {
    const [hi, lo] = a >= b ? [a, b] : [b, a];
    return (hi + 0.05) / (lo + 0.05);
}

function stackLuminance(layers: Array<{ srgb: [number, number, number]; alpha: number }>): number {
    let acc = layers[0].srgb;
    for (let i = 1; i < layers.length; i++) {
        const top = layers[i];
        acc = acc.map((c, j) => top.srgb[j] * top.alpha + c * (1 - top.alpha)) as [number, number, number];
    }
    return luminance(acc);
}

function surfaceStack(vars: Map<string, string>, surface: 'card' | 'background' | 'zebra' | 'hover' | 'band') {
    const card = {srgb: parseOklch(resolveVar(vars, '--card')).srgb, alpha: 1};
    if (surface === 'card') return [card];
    if (surface === 'background') return [{srgb: parseOklch(resolveVar(vars, '--background')).srgb, alpha: 1}];
    if (surface === 'zebra') return [card, {srgb: parseOklch(resolveVar(vars, '--muted')).srgb, alpha: 0.35}];
    if (surface === 'hover') return [card, {srgb: parseOklch(resolveVar(vars, '--accent')).srgb, alpha: 0.6}];
    return [card, {srgb: parseOklch(resolveVar(vars, '--muted')).srgb, alpha: 0.5}];
}

const ALL_SURFACES = ['card', 'background', 'zebra', 'hover', 'band'] as const;

const ALL_ROLES: MethodSignaturePart[] = ['method', 'type', 'class', 'package', 'punctuation'];

const EXPECTED_CLASSES: Record<MethodSignaturePart, string> = {
    method: 'text-sig-method font-semibold',
    type: 'text-sig-type',
    class: 'text-sig-class font-medium',
    package: 'text-sig-package',
    punctuation: 'text-sig-punctuation',
};

describe('methodSignatureClass', () => {
    it('maps every semantic role to its pinned class string', () => {
        for (const role of ALL_ROLES) {
            expect(methodSignatureClass(role), role).toBe(EXPECTED_CLASSES[role]);
        }
    });

    it('is exhaustive over the semantic roles', () => {
        expect(Object.keys(EXPECTED_CLASSES).sort()).toEqual(
            ['class', 'method', 'package', 'punctuation', 'type'],
        );
    });

    it('never carries compiler- or level-family classes', () => {
        for (const role of ALL_ROLES) {
            const className = methodSignatureClass(role);
            expect(className).not.toMatch(/compiler-/);
            expect(className).not.toMatch(/level-/);
        }
    });

    it('reserves the strongest emphasis for the method name', () => {
        expect(methodSignatureClass('method')).toContain('font-semibold');
        expect(methodSignatureClass('class')).toContain('font-medium');
        expect(methodSignatureClass('type')).not.toContain('font-');
        expect(methodSignatureClass('package')).not.toContain('font-');
        expect(methodSignatureClass('punctuation')).not.toContain('font-');
    });
});

describe('level independence', () => {
    it('keeps signature roles away from the level ladder hue and classes', () => {
        for (const role of ALL_ROLES) {
            expect(methodSignatureClass(role)).not.toMatch(/level-/);
        }
        const levelRung = levelBadgeClass();
        for (const role of ALL_ROLES) {
            expect(methodSignatureClass(role)).not.toBe(levelRung);
        }
    });

    function levelBadgeClass(): string {
        return levelBadge(Level.LEVEL_3).className;
    }
});

describe('sig tokens in index.css', () => {
    it('defines all five signature tokens in the light and dark theme blocks', () => {
        for (const selector of [':root', '.dark']) {
            const vars = themeVars(selector);
            for (const token of ['--sig-method', '--sig-type', '--sig-class', '--sig-package', '--sig-punctuation']) {
                expect(vars.has(token), `${selector} is missing ${token}`).toBe(true);
            }
        }
    });

    it('exposes every signature token through @theme inline', () => {
        const start = css.indexOf('@theme inline');
        const end = css.indexOf('}', start);
        const body = css.slice(start, end);
        for (const token of ['method', 'type', 'class', 'package', 'punctuation']) {
            expect(body).toContain(`--color-sig-${token}: var(--sig-${token})`);
        }
    });

    it('keeps the method token neutral and the secondary tokens quieter than it', () => {
        for (const vars of Object.values(themes)) {
            const method = parseOklch(resolveVar(vars, '--sig-method'));
            expect(method.chroma, 'sig-method chroma must stay neutral (<= 0.03)').toBeLessThanOrEqual(0.03);

            const type = parseOklch(resolveVar(vars, '--sig-type'));
            const cls = parseOklch(resolveVar(vars, '--sig-class'));

            expect(type.chroma, 'sig-type chroma must stay neutral (<= 0.03)').toBeLessThanOrEqual(0.03);
            expect(cls.chroma, 'sig-class chroma must stay neutral (<= 0.03)').toBeLessThanOrEqual(0.03);
        }
    });

    it('aliases package and punctuation to muted-foreground', () => {
        for (const selector of [':root', '.dark']) {
            const vars = parseBlockVars(css, selector);
            expect(vars.get('--sig-package')).toBe('var(--muted-foreground)');
            expect(vars.get('--sig-punctuation')).toBe('var(--muted-foreground)');
        }
    });
});

function themeVars(selector: string): Set<string> {
    const start = css.indexOf(`${selector} {`);
    const vars = new Set<string>();
    for (const m of css.slice(start, css.indexOf('\n}', start)).matchAll(/(--[\w-]+)\s*:/g)) vars.add(m[1]);
    return vars;
}

describe('method-signature token contrast', () => {
    const worstByRole = new Map<MethodSignaturePart, number>();

    it('keeps every role >= 4.5:1 on every surface in both themes', () => {
        const failures: string[] = [];
        for (const [themeName, vars] of Object.entries(themes)) {
            for (const role of ALL_ROLES) {
                const token = `--sig-${role}`;
                const text = parseOklch(resolveVar(vars, token)).srgb;
                for (const surface of ALL_SURFACES) {
                    const ratio = contrast(luminance(text), stackLuminance(surfaceStack(vars, surface)));
                    worstByRole.set(role, Math.min(worstByRole.get(role) ?? Infinity, ratio));
                    if (ratio < 4.5) {
                        failures.push(`${themeName}/${surface}: ${token} = ${ratio.toFixed(2)} (min 4.5)`);
                    }
                }
            }
        }
        expect(failures, failures.join('\n')).toEqual([]);
    });

    it('preserves the hierarchy: method ink is the strongest, package/punctuation the quietest', () => {
        const method = worstByRole.get('method')!;
        const type = worstByRole.get('type')!;
        const cls = worstByRole.get('class')!;
        const pkg = worstByRole.get('package')!;
        const punct = worstByRole.get('punctuation')!;

        expect(method).toBeGreaterThan(type);
        expect(method).toBeGreaterThan(cls);
        expect(type).toBeGreaterThan(pkg);
        expect(type).toBeGreaterThan(punct);
        expect(type).toBe(cls);
        expect(pkg).toBe(punct);
    });
});
