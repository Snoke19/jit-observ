import type {ScaleLinear} from 'd3';
import {useMemo} from 'react';
import {computeRulerTicks, type RulerTickModel} from './ruler.ts';

// Minor ticks are drawn as grid lines only once they are at least this far
// apart. (Whether a minor tick also gets a *label* is a separate, ruler-only
// rendering decision -- see MINOR_LABEL_SPACING_PX in TimeRuler.tsx -- so
// that threshold no longer lives here.)
const MIN_GRID_MINOR_SPACING_PX = 12;

type RulerModelInputs = {
    scale: ScaleLinear<number, number>;
    scrollLeft: number;
    viewportWidth: number;
    contentWidth: number;
    tickPadPx: number;
    targetPixelsPerTick: number;
    minTickCount: number;
    maxTickCount: number;
};

/**
 * Tick *placement* only -- where majors/minors fall, derived from
 * scale/scroll/size. Shared by TimeRuler (the sticky label strip) and
 * TimelineGrid (the full-height gridlines) so the placement algorithm in
 * computeRulerTicks runs once per render instead of twice. Anything about
 * how ticks are *formatted or labeled* belongs entirely to TimeRuler now,
 * not here.
 */
export function useRulerModel({
                                  scale,
                                  scrollLeft,
                                  viewportWidth,
                                  contentWidth,
                                  tickPadPx,
                                  targetPixelsPerTick,
                                  minTickCount,
                                  maxTickCount
                              }: RulerModelInputs) {
    const rulerTicks = useMemo<RulerTickModel>(
        () => computeRulerTicks(
            scale,
            {scrollLeft, viewportWidth, contentWidth},
            tickPadPx,
            {targetPixelsPerTick, minTickCount, maxTickCount},
        ),
        [scale, scrollLeft, viewportWidth, contentWidth, tickPadPx, targetPixelsPerTick, minTickCount, maxTickCount],
    );

    const gridMinorTicks = useMemo(
        () => rulerTicks.minorSpacingPx >= MIN_GRID_MINOR_SPACING_PX
            ? rulerTicks.minors.map(({value}) => value)
            : [],
        [rulerTicks],
    );

    return {rulerTicks, gridMinorTicks};
}