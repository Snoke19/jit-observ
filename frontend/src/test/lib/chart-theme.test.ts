import {afterEach, describe, expect, it} from 'vitest';
import {chartTheme, toSrgb} from '@/lib/charts/chart-theme.ts';

afterEach(() => {
    document.documentElement.style.removeProperty('--chart-1');
    document.documentElement.style.removeProperty('--timeline-global-line');
    document.documentElement.style.removeProperty('--font-mono');
});

describe('toSrgb', () => {
    it('converts oklch anchors to sRGB', () => {
        expect(toSrgb('oklch(0.62796 0.25768 29.234)')).toBe('rgb(255, 0, 0)');
        expect(toSrgb('oklch(0.86644 0.29483 142.495)')).toBe('rgb(0, 255, 0)');
        expect(toSrgb('oklch(0.45201 0.31321 264.052)')).toBe('rgb(0, 0, 255)');
        expect(toSrgb('oklch(1 0 0)')).toBe('rgb(255, 255, 255)');
        expect(toSrgb('oklch(0 0 0)')).toBe('rgb(0, 0, 0)');
    });

    it('converts a percentage alpha suffix to a fraction', () => {
        expect(toSrgb('oklch(1 0 0 / 12%)')).toBe('rgba(255, 255, 255, 0.12)');
        expect(toSrgb('oklch(0.68 0.09 250 / 50%)', 0.25)).toBe('rgba(109, 157, 206, 0.25)');
    });

    it('applies an alpha override', () => {
        expect(toSrgb('oklch(1 0 0)', 0.25)).toBe('rgba(255, 255, 255, 0.25)');
        expect(toSrgb('oklch(1 0 0)', 0)).toBe('rgba(255, 255, 255, 0)');
    });

    it('passes through colors zrender already parses', () => {
        expect(toSrgb('#7f96c9')).toBe('#7f96c9');
        expect(toSrgb('rgb(1, 2, 3)')).toBe('rgb(1, 2, 3)');
    });
});

describe('chartTheme', () => {
    it('reads and converts the design tokens', () => {
        document.documentElement.style.setProperty('--timeline-global-line', 'oklch(0.48 0.035 255)');
        document.documentElement.style.setProperty('--chart-1', 'oklch(0.68 0.09 250)');
        document.documentElement.style.setProperty('--font-mono', 'mono, monospace');

        const theme = chartTheme();

        expect(theme.line).toBe(toSrgb('oklch(0.48 0.035 255)'));
        expect(theme.lineFaint).toBe(toSrgb('oklch(0.48 0.035 255)', 0.08));
        expect(theme.line).not.toBe(toSrgb('oklch(0.68 0.09 250)'));
        expect(theme.fontFamily).toBe('mono, monospace');
    });

    it('leaves tokens undefined when they are not defined', () => {
        expect(chartTheme().line).toBeUndefined();
    });
});
