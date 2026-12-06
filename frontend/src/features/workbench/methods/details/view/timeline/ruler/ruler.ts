import type {ScaleLinear} from 'd3';
import {format, ticks as d3Ticks, tickStep} from 'd3';

type MinorTick = { value: number; mid: boolean };
type TimeUnit = { factor: number; suffix: string };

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

type RulerWindow = {
    scrollLeft: number;
    viewportWidth: number;
    contentWidth: number;
};

type TickBudget = {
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

const UNIT_MS: TimeUnit = {factor: 1000, suffix: 'ms'};
const UNIT_S: TimeUnit = {factor: 1, suffix: 's'};
const UNIT_MIN: TimeUnit = {factor: 1 / 60, suffix: 'min'};

export function timeUnitForStep(stepSeconds: number): TimeUnit {
    const safeStep = Number.isFinite(stepSeconds) && stepSeconds > 0 ? stepSeconds : 1;
    if (safeStep < 1) return UNIT_MS;
    if (safeStep < 60) return UNIT_S;
    return UNIT_MIN;
}

function stepDecimals(scaledStep: number): number {
    if (!Number.isFinite(scaledStep) || scaledStep <= 0) return 0;
    return Math.min(MAX_LABEL_DECIMALS, Math.max(0, Math.ceil(-Math.log10(scaledStep)) + 1));
}

function minorSubdivisions(step: number): number {
    const safeStep = Number.isFinite(step) && step > 0 ? step : 1;
    const mantissa = safeStep / Math.pow(10, Math.floor(Math.log10(safeStep)));
    if (Math.abs(mantissa - 2) < 0.5) return 4;
    if (Math.abs(mantissa - 5) < 0.5) return 5;
    return 10;
}

function decimalFormatterForStep(step: number, factor: number): (scaledValue: number) => string {
    const safeStep = Number.isFinite(step) && step > 0 ? step : 1;
    const scaledStep = safeStep * factor;
    const decimals = stepDecimals(scaledStep);
    return !Number.isFinite(scaledStep) || scaledStep === 0 || decimals === MAX_LABEL_DECIMALS
        ? formatScientific
        : format(`,.${decimals}~f`);
}

export function createTickFormatter(stepSeconds: number, unit: TimeUnit): (value: number) => string {
    const {factor, suffix} = unit;
    const fmt = decimalFormatterForStep(stepSeconds, factor);
    return (value: number) => {
        if (!Number.isFinite(value)) return '—';
        const scaledValue = value * factor;
        return Number.isFinite(scaledValue)
            ? `${fmt(scaledValue)} ${suffix}`
            : `${formatScientific(value)} s`;
    };
}

export function createMinorTickFormatter(minorStep: number, unit: TimeUnit): (value: number) => string {
    const {factor} = unit;
    const fmt = decimalFormatterForStep(minorStep, factor);
    return (value: number) => {
        if (!Number.isFinite(value)) return '—';
        const scaledValue = value * factor;
        return Number.isFinite(scaledValue) ? fmt(scaledValue) : formatScientific(value);
    };
}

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
        ? Math.max(1, Math.floor(budget.minTickCount)) : 1;
    const maxCount = Number.isFinite(budget.maxTickCount) && budget.maxTickCount >= minCount
        ? Math.floor(budget.maxTickCount) : minCount;
    const clampCount = (n: number) => Math.min(maxCount, Math.max(minCount, n));

    const pxPerUnit = validScale && domainMax > domainMin
        ? Math.abs(scale(domainMax) - scale(domainMin)) / (domainMax - domainMin)
        : 0;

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

    let referenceSpan = domainMax - domainMin;
    if (validScale) {
        const refStart = scale.invert(0);
        const refStop = scale.invert(width + 2 * padding);
        if (Number.isFinite(refStart) && Number.isFinite(refStop)) {
            referenceSpan = Math.abs(refStop - refStart);
        }
    }
    const referenceCount = clampCount(Math.round(width / target));
    const referenceStep = referenceSpan > 0 ? tickStep(0, referenceSpan, referenceCount) : 0;
    const unit = timeUnitForStep(referenceStep);

    const windowPx = (stop - start) * pxPerUnit;
    const placeCount = clampCount(Math.round((windowPx > 0 ? windowPx : width) / target));

    let majors = domainMin === domainMax ? [domainMin] : d3Ticks(start, stop, placeCount).filter(Number.isFinite);
    let step = majors.length > 1 ? majors[1] - majors[0] : tickStep(start, stop, placeCount);
    if (!Number.isFinite(step) || step <= 0) step = stop > start ? stop - start : 0;
    if (majors.length === 0) {
        const candidate = step > 0 ? Math.round(((start + stop) / 2) / step) * step : start;
        majors = [Number.isFinite(candidate) && candidate >= start && candidate <= stop
            ? candidate : domainMin];
    }

    const subdiv = minorSubdivisions(step);
    const minorStep = step / subdiv;
    const minorSpacingPx = Number.isFinite(minorStep) && minorStep > 0 && Number.isFinite(pxPerUnit)
        ? minorStep * pxPerUnit : 0;
    const minors: MinorTick[] = [];
    if (Number.isFinite(minorStep) && minorStep > 0 && minorSpacingPx >= MIN_MINOR_SPACING_PX) {

        const half = subdiv / 2;
        const i0 = Math.ceil(start / minorStep - 1e-9);
        const i1 = Math.floor(stop / minorStep + 1e-9);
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
    anchorPx: number;
    widthPx: number;
    align: 'left' | 'center' | 'right';
};

export function layoutMajorTickLabels(
    majors: number[],
    scale: ScaleLinear<number, number>,
    formatTick: (value: number) => string,
    scrollLeft: number,
    viewportWidth: number,
): MajorTickLabel[] {

    if (!Number.isFinite(viewportWidth) || viewportWidth <= 0) return [];

    const leftEdge = Number.isFinite(scrollLeft) ? Math.max(0, scrollLeft) : 0;
    const positioned = majors
        .map(value => ({value, x: scale(value)}))
        .filter(({x}) => Number.isFinite(x))
        .sort((a, b) => a.x - b.x);
    let previousEnd = -Infinity;

    const labels: MajorTickLabel[] = [];

    for (const {value, x} of positioned) {
        const textWidth = formatTick(value).length * LABEL_CHARACTER_WIDTH_PX + LABEL_HORIZONTAL_PADDING_PX;
        if (textWidth > viewportWidth) continue;
        const visibleX = x - leftEdge;
        if (visibleX + textWidth / 2 < 0 || visibleX - textWidth / 2 > viewportWidth) continue;

        const align = visibleX - textWidth / 2 < 0 ? 'left'
            : visibleX + textWidth / 2 > viewportWidth ? 'right' : 'center';
        const labelStart = align === 'left' ? Math.max(0, visibleX)
            : align === 'right' ? Math.min(viewportWidth, visibleX) - textWidth
                : visibleX - textWidth / 2;

        if (labelStart < 0) continue;
        if (labelStart < previousEnd + LABEL_GAP_PX) continue;

        const anchorPx = align === 'left' ? leftEdge + labelStart
            : align === 'right' ? leftEdge + labelStart + textWidth
                : x;
        labels.push({value, anchorPx, widthPx: textWidth, align});
        previousEnd = labelStart + textWidth;
    }
    return labels;
}
