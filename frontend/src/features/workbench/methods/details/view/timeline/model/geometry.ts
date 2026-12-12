import type {ScaleLinear} from 'd3';
import {max} from 'd3';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

const MIN_BAR_WIDTH_PX = 2;

export type BarInterval = {
    startPx: number;
    widthPx: number;
};

export function computeMarkerPosition(timestamp: number | null,
                                      scale: ScaleLinear<number, number>,
                                      maxPx: number): number | null {
    const seconds = validSeconds(timestamp);

    if (seconds === null || !Number.isFinite(maxPx) || maxPx <= 0) {
        return null;
    }

    const x = scale(seconds);

    return Number.isFinite(x) && x >= 0 && x < maxPx ? x : null;
}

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
    if (validStart === null || validEnd === null || validEnd < validStart || !Number.isFinite(maxPx) || maxPx <= 0) return null;

    const rawStartPx = scale(validStart);
    const rawEndPx = scale(validEnd);
    if (!Number.isFinite(rawStartPx) || !Number.isFinite(rawEndPx) || rawEndPx < rawStartPx) return null;
    if (rawEndPx < 0 || rawStartPx >= maxPx) return null;
    if (rawEndPx === 0 && !(rawStartPx === 0 && validStart === validEnd)) return null;

    const startPx = Math.max(0, rawStartPx);
    const endPx = Math.min(rawEndPx, maxPx);
    const availablePx = maxPx - startPx;
    const widthPx = Math.min(Math.max(endPx - startPx, MIN_BAR_WIDTH_PX), availablePx);
    return Number.isFinite(widthPx) && widthPx > 0 ? {startPx, widthPx} : null;
}

export function queuedSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.queued?.stampSeconds ?? null;
}

export function compileStartSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.task?.stampSeconds ?? null;
}

export function methodEmitSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.nmethod?.stampSeconds ?? null;
}

export function taskDoneSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.taskDone?.stampSeconds ?? null;
}

export function computeDomainMax(entries: CompilationTimelineEntry[]): number {
    return max(
        entries.flatMap(entry => [queuedSeconds(entry), compileStartSeconds(entry), methodEmitSeconds(entry)]),
        validSeconds,
    ) ?? 0;
}

export function maxZoomForWidth(baseWidth: number, maxZoom: number, maxContentWidthPx: number): number {
    if (!Number.isFinite(maxZoom) || maxZoom <= 0 || !Number.isFinite(maxContentWidthPx) || maxContentWidthPx <= 0) return 1;
    if (!Number.isFinite(baseWidth) || baseWidth <= 0) return maxZoom;
    return Math.min(maxZoom, maxContentWidthPx / baseWidth);
}