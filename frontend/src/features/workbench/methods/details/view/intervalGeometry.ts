import type {ScaleLinear} from 'd3';

const MIN_BAR_WIDTH_PX = 2;

export type BarInterval = {
    startPx: number;
    widthPx: number;
};

export function validSeconds(value: number | null): number | null {
    return value !== null && Number.isFinite(value) && value >= 0 ? value : null;
}

export function computeInterval(
    start: number | null,
    end: number | null,
    scale: ScaleLinear<number, number>,
    maxPx: number,
): BarInterval | null {
    const validStart = validSeconds(start);
    const validEnd = validSeconds(end);
    if (validStart === null || validEnd === null || validEnd < validStart || maxPx <= 0) return null;

    const startPx = scale(validStart);
    if (startPx < 0 || startPx >= maxPx) return null;

    const availablePx = maxPx - startPx;
    const endPx = Math.min(scale(validEnd), maxPx);
    const widthPx = Math.min(Math.max(endPx - startPx, MIN_BAR_WIDTH_PX), availablePx);
    return widthPx > 0 ? {startPx, widthPx} : null;
}
