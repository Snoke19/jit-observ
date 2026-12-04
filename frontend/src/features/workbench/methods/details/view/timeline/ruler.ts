import type {ScaleLinear} from 'd3';
import {format, ticks as d3Ticks, tickStep} from 'd3';

export type MinorTick = { value: number; mid: boolean };

export type TimeUnit = { factor: number; suffix: string };

export type RulerTickModel = {
    majors: number[];
    minors: MinorTick[];
    step: number;
    minorStep: number;
    minorSpacingPx: number;
    /**
     * The ms/s/min unit to render labels in. Chosen from a zoom-only
     * reference span (see computeRulerTicks), NOT from `step` above -- so it
     * changes only when you zoom, never merely from panning or from the
     * visible window getting clipped near the start/end of the domain.
     */
    unit: TimeUnit;
};

export type RulerWindow = {
    scrollLeft: number;
    viewportWidth: number;
    contentWidth: number;
};

export type TickBudget = {
    targetPixelsPerTick: number;
    minTickCount: number;
    maxTickCount: number;
};

// Minor marks appear once they are at least this far apart.
const MIN_MINOR_SPACING_PX = 7;
const MAX_LABEL_DECIMALS = 15;
const LABEL_CHARACTER_WIDTH_PX = 6;
const LABEL_HORIZONTAL_PADDING_PX = 8;
const LABEL_GAP_PX = 2;
const formatScientific = format('.6~g');

/**
 * Unit for a given step size: milliseconds below 1 s, seconds below 1 min,
 * minutes beyond. Exported so any other display of a timeline value (e.g. a
 * hover/crosshair readout) can be told which unit to use instead of
 * re-deriving it from a locally-computed, possibly scroll-dependent step --
 * see computeRulerTicks' `unit` field for the one you normally want.
 */
export function timeUnitForStep(stepSeconds: number): TimeUnit {
    const safeStep = Number.isFinite(stepSeconds) && stepSeconds > 0 ? stepSeconds : 1;
    if (safeStep < 1) return {factor: 1000, suffix: 'ms'};
    if (safeStep < 60) return {factor: 1, suffix: 's'};
    return {factor: 1 / 60, suffix: 'min'};
}

/**
 * Decimals needed so values spaced `scaledStep` apart never round onto each
 * other. Must handle any mantissa: the minutes conversion (seconds / 60)
 * produces steps like 0.8333... where exponent-based precision (e.g.
 * d3.precisionFixed) under-counts and labels start lying (50 s -> "0.8 min").
 */
function stepDecimals(scaledStep: number): number {
    if (!Number.isFinite(scaledStep) || scaledStep <= 0) return 0;
    return Math.min(MAX_LABEL_DECIMALS, Math.max(0, Math.ceil(-Math.log10(scaledStep)) + 1));
}

/**
 * D3 major steps are always 1, 2 or 5 x 10^n. Subdivide them the way a
 * physical ruler does: 1 -> tenths, 2 -> quarters, 5 -> fifths.
 */
export function minorSubdivisions(step: number): number {
    const safeStep = Number.isFinite(step) && step > 0 ? step : 1;
    const mantissa = safeStep / Math.pow(10, Math.floor(Math.log10(safeStep)));
    if (Math.abs(mantissa - 2) < 0.5) return 4;
    if (Math.abs(mantissa - 5) < 0.5) return 5;
    return 10;
}

export function createTickFormatter(stepSeconds: number, unit: TimeUnit): (value: number) => string {
    const {factor, suffix} = unit;
    const safeStep = Number.isFinite(stepSeconds) && stepSeconds > 0 ? stepSeconds : 1;
    const scaledStep = safeStep * factor;
    const decimals = stepDecimals(scaledStep);
    const fmt = !Number.isFinite(scaledStep) || scaledStep === 0 || decimals === MAX_LABEL_DECIMALS
        ? format('.6~g')
        : format(`,.${decimals}~f`);
    return (value: number) => {
        if (!Number.isFinite(value)) return '—';
        const scaledValue = value * factor;
        return Number.isFinite(scaledValue)
            ? `${fmt(scaledValue)} ${suffix}`
            : `${formatScientific(value)} s`;
    };
}

/**
 * Minor labels are bare numbers in the *major* unit (the suffix on the
 * nearest major label carries the unit), with decimals derived from the
 * minor step so e.g. a 0.05 ms gradation never rounds to "0.1". Takes the
 * same `unit` as createTickFormatter (rather than re-deriving it from
 * majorStep) so minor and major labels can never disagree on unit.
 */
export function createMinorTickFormatter(minorStep: number, unit: TimeUnit): (value: number) => string {
    const {factor} = unit;
    const safeStep = Number.isFinite(minorStep) && minorStep > 0 ? minorStep : 1;
    const scaledStep = safeStep * factor;
    const decimals = stepDecimals(scaledStep);
    const fmt = !Number.isFinite(scaledStep) || scaledStep === 0 || decimals === MAX_LABEL_DECIMALS
        ? format('.6~g')
        : format(`,.${decimals}~f`);
    return (value: number) => {
        if (!Number.isFinite(value)) return '—';
        const scaledValue = value * factor;
        return Number.isFinite(scaledValue) ? fmt(scaledValue) : formatScientific(value);
    };
}

/**
 * Major ticks for the visible window (plus a pad on both sides so labels
 * don't pop in during fast scrolls) and a ruler gradation of minor/mid marks
 * between them. Degenerate domains keep their exact point and have no minor
 * spacing rather than inventing a time step.
 *
 * Unit selection is intentionally decoupled from tick placement. Tick
 * *placement* (`majors`/`minors`/`step`) is driven by the real, possibly
 * domain-clamped visible window, because that's what determines how many
 * ticks actually fit on screen right now. The *unit* (ms vs s vs min) is
 * driven by a separate "reference span": the amount of time one padded
 * viewport-width would cover at the current pixel density (current zoom),
 * computed from `scale` alone with no scrollLeft or domain-clamping
 * involved. That makes the unit a pure function of zoom -- it can't change
 * from panning, and it can't flicker to a finer unit just because you've
 * scrolled to the start/end of the domain where the clamped visible window
 * happens to be narrower than a full viewport. This is the same contract
 * profilers like Chrome DevTools' Performance panel and Perfetto use: the
 * ruler's unit only changes when you zoom.
 */
export function computeRulerTicks(scale: ScaleLinear<number, number>,
                                  window: RulerWindow,
                                  padPx: number,
                                  budget: TickBudget): RulerTickModel {
    const rawDomain = scale.domain();
    const finiteDomain = rawDomain.length >= 2 && Number.isFinite(rawDomain[0]) && Number.isFinite(rawDomain[1]);
    const domainMin = finiteDomain ? Math.min(rawDomain[0], rawDomain[1]) : 0;
    const domainMax = finiteDomain ? Math.max(rawDomain[0], rawDomain[1]) : domainMin;
    const width = Number.isFinite(window.viewportWidth) && window.viewportWidth > 0
        ? window.viewportWidth
        : Number.isFinite(window.contentWidth) && window.contentWidth > 0 ? window.contentWidth : 0;
    const scrollLeft = Number.isFinite(window.scrollLeft) ? Math.max(0, window.scrollLeft) : 0;
    const padding = Number.isFinite(padPx) ? Math.max(0, padPx) : 0;
    const range = scale.range();
    const validScale = finiteDomain && range.length >= 2 && Number.isFinite(range[0])
        && Number.isFinite(range[1]) && range[0] !== range[1];

    const target = Number.isFinite(budget.targetPixelsPerTick) && budget.targetPixelsPerTick > 0
        ? budget.targetPixelsPerTick : 1;
    const minCount = Number.isFinite(budget.minTickCount) && budget.minTickCount > 0
        ? Math.floor(budget.minTickCount) : 1;
    const maxCount = Number.isFinite(budget.maxTickCount) && budget.maxTickCount >= minCount
        ? Math.floor(budget.maxTickCount) : minCount;
    const count = Math.min(maxCount, Math.max(minCount, Math.round(width / target)));

    // Reference span: the time one padded viewport covers at this zoom,
    // anchored at the scale's own origin (0) rather than scrollLeft -- so
    // panning can never change it, only zooming (which changes `scale`,
    // specifically its pixels-per-second) can.
    let referenceSpan = domainMax - domainMin;
    if (validScale) {
        const refStart = scale.invert(0);
        const refStop = scale.invert(width + 2 * padding);
        if (Number.isFinite(refStart) && Number.isFinite(refStop)) {
            referenceSpan = Math.abs(refStop - refStart);
        }
    }
    const referenceStep = referenceSpan > 0 ? tickStep(0, referenceSpan, count) : 0;
    const unit = timeUnitForStep(referenceStep);

    let start = domainMin;
    let stop = domainMax;
    if (validScale) {
        const visibleStart = scale.invert(Math.max(0, scrollLeft - padding));
        const visibleStop = scale.invert(scrollLeft + width + padding);
        if (Number.isFinite(visibleStart) && Number.isFinite(visibleStop)) {
            start = Math.max(domainMin, Math.min(domainMax, Math.min(visibleStart, visibleStop)));
            stop = Math.max(domainMin, Math.min(domainMax, Math.max(visibleStart, visibleStop)));
        }
    }

    let majors = domainMin === domainMax ? [domainMin] : d3Ticks(start, stop, count).filter(Number.isFinite);
    let step = majors.length > 1 ? majors[1] - majors[0] : tickStep(start, stop, count);
    if (!Number.isFinite(step) || step <= 0) step = stop > start ? stop - start : 0;
    if (majors.length === 0) {
        const candidate = step > 0 ? Math.round(((start + stop) / 2) / step) * step : start;
        majors = [Number.isFinite(candidate) && candidate >= domainMin && candidate <= domainMax
            ? candidate : domainMin];
    }

    const subdiv = minorSubdivisions(step);
    const minorStep = step / subdiv;
    const minorSpacing = scale(minorStep) - scale(0);
    const minorSpacingPx = Number.isFinite(minorSpacing) ? Math.abs(minorSpacing) : 0;
    const minors: MinorTick[] = [];
    if (Number.isFinite(minorStep) && minorStep > 0 && minorSpacingPx >= MIN_MINOR_SPACING_PX) {
        const half = subdiv / 2;
        // Index-based walk (i * minorStep) avoids float drift; majors sit
        // exactly on multiples of `subdiv`, so they are skipped here.
        const i0 = Math.ceil(start / minorStep - 1e-9);
        const i1 = Math.floor(stop / minorStep + 1e-9);
        // The walk covers the *padded* window, so the budget must cover it too:
        // budgeting on `width` alone silently dropped the entire gradation just
        // above MIN_MINOR_SPACING_PX. Clamp instead of bailing, so a runaway
        // window truncates rather than rendering nothing. Both guards are
        // loop-invariant, so they are evaluated once, outside the loop.
        const maxMinorSpan = Math.ceil((width + 2 * padding) / MIN_MINOR_SPACING_PX) + 2;
        const last = Math.min(i1, i0 + maxMinorSpan);
        if (Number.isSafeInteger(i0) && Number.isSafeInteger(last)) {
            for (let i = i0; i <= last; i++) {
                if (i % subdiv === 0) continue;
                const value = i * minorStep;
                if (Number.isFinite(value) && value >= domainMin && value <= domainMax) {
                    minors.push({value, mid: subdiv % 2 === 0 && i % half === 0});
                }
            }
        }
    }
    return {
        majors,
        minors,
        step: Number.isFinite(step) && step > 0 ? step : 0,
        minorStep: Number.isFinite(minorStep) && minorStep > 0 ? minorStep : 0,
        minorSpacingPx,
        unit,
    };
}

export type MajorTickLabel = {
    value: number;
    leftPx: number;
    widthPx: number;
    align: 'left' | 'center' | 'right';
};

/**
 * Place visible labels with a linear sweep; tick marks are rendered separately.
 * The sweep only accepts a label that starts past the previous one's end, so
 * the returned labels are disjoint and ordered left-to-right. Callers rely on
 * that (see nearMajorLabel in MethodTimeline.tsx).
 */
export function layoutMajorTickLabels(
    majors: number[],
    scale: ScaleLinear<number, number>,
    formatTick: (value: number) => string,
    scrollLeft: number,
    viewportWidth: number,
): MajorTickLabel[] {
    if (!Number.isFinite(viewportWidth) || viewportWidth <= 0) return [];
    const leftEdge = Number.isFinite(scrollLeft) ? Math.max(0, scrollLeft) : 0;
    let previousEnd = -Infinity;
    const labels: MajorTickLabel[] = [];

    for (const value of majors) {
        const x = scale(value);
        if (!Number.isFinite(x)) continue;
        const textWidth = formatTick(value).length * LABEL_CHARACTER_WIDTH_PX + LABEL_HORIZONTAL_PADDING_PX;
        if (textWidth > viewportWidth) continue;
        const visibleX = x - leftEdge;
        if (visibleX + textWidth / 2 < 0 || visibleX - textWidth / 2 > viewportWidth) continue;

        const align = visibleX - textWidth / 2 < 0 ? 'left'
            : visibleX + textWidth / 2 > viewportWidth ? 'right' : 'center';
        const labelStart = align === 'left' ? Math.max(0, visibleX)
            : align === 'right' ? Math.min(viewportWidth, visibleX) - textWidth
                : visibleX - textWidth / 2;
        // Right-alignment can push the start negative when the pane is narrower
        // than ~1.5 label widths; that would slip past the previousEnd check.
        if (labelStart < 0) continue;
        if (labelStart < previousEnd + LABEL_GAP_PX) continue;

        const leftPx = align === 'left' ? leftEdge + labelStart
            : align === 'right' ? leftEdge + labelStart + textWidth
                : x;
        labels.push({value, leftPx, widthPx: textWidth, align});
        previousEnd = labelStart + textWidth;
    }
    return labels;
}