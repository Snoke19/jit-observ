/**
 * Theme values for ECharts. zrender parses only hex/rgb(a)/hsl(a) colors, so
 * the `oklch()` design tokens in `index.css` are converted to sRGB here before
 * they reach a chart option.
 */

export type ChartTheme = {
    readonly line: string | undefined;
    readonly lineFaint: string | undefined;
    readonly text: string | undefined;
    readonly muted: string | undefined;
    readonly border: string | undefined;
    readonly surface: string | undefined;
    readonly fontFamily: string | undefined;
    readonly token: (name: string, alpha?: number) => string | undefined;
};

const OKLCH_PATTERN = /^oklch\(\s*([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+)(%)?)?\s*\)$/i;

/**
 * Converts an `oklch()` color to `rgb()`/`rgba()`. Other formats pass through
 * unchanged, including the alpha suffix of `oklch(L C H / A)`.
 *
 * shortcut: `none` components fall through unconverted, which zrender cannot
 * parse; the tokens in `index.css` never use them. Percentage alpha (used by
 * the dark `--border`) is converted to a fraction.
 */
export function toSrgb(color: string, alpha?: number): string {
    const match = OKLCH_PATTERN.exec(color.trim());
    if (!match) return color;

    const lightness = Number(match[1]);
    const hue = (Number(match[3]) * Math.PI) / 180;
    const a = Number(match[2]) * Math.cos(hue);
    const b = Number(match[2]) * Math.sin(hue);

    const long = (lightness + 0.3963377774 * a + 0.2158037573 * b) ** 3;
    const medium = (lightness - 0.1055613458 * a - 0.0638541728 * b) ** 3;
    const short = (lightness - 0.0894841775 * a - 1.2914855480 * b) ** 3;

    const channels = [
        4.0767416621 * long - 3.3077115913 * medium + 0.2309699292 * short,
        -1.2684380046 * long + 2.6097574011 * medium - 0.3413193965 * short,
        -0.0041960863 * long - 0.7034186147 * medium + 1.7076147010 * short,
    ].map(linear => Math.round(255 * encodeSrgb(linear)));

    const tokenAlpha = match[4] === undefined ? 1 : Number(match[4]) / (match[5] ? 100 : 1);
    const opacity = alpha ?? tokenAlpha;
    return opacity < 1
        ? `rgba(${channels.join(', ')}, ${opacity})`
        : `rgb(${channels.join(', ')})`;
}

function encodeSrgb(linear: number): number {
    const clamped = Math.min(1, Math.max(0, linear));
    return clamped <= 0.0031308 ? 12.92 * clamped : 1.055 * clamped ** (1 / 2.4) - 0.055;
}

/** Resolves the semantic tokens a chart draws with; undefined when absent. */
export function chartTheme(): ChartTheme {
    const root = getComputedStyle(document.documentElement);
    const token = (name: string, alpha?: number) => {
        const value = root.getPropertyValue(name).trim();
        return value ? toSrgb(value, alpha) : undefined;
    };

    return {
        line: token('--timeline-global-line'),
        lineFaint: token('--timeline-global-line', 0.08),
        text: token('--foreground'),
        muted: token('--muted-foreground'),
        border: token('--border'),
        surface: token('--card'),
        fontFamily: root.getPropertyValue('--font-mono').trim() || undefined,
        token,
    };
}
