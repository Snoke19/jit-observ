import {describe, expect, it} from 'vitest';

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
    return {srgb: oklchToSrgb(+m[1], +m[2], +m[3]), alpha};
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
