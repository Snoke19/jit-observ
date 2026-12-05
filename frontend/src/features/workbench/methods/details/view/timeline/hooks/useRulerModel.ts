import type {ScaleLinear} from 'd3';
import {useMemo} from 'react';
import {TIMELINE_SCALE} from '../model/constants.ts';
import {computeRulerTicks, createMinorTickFormatter, createTickFormatter, type RulerTickModel} from '../model/ruler.ts';

// Minor ticks are labelled only once they are at least this far apart, and
// drawn as grid lines only once they are at least MIN_GRID_MINOR_SPACING_PX
// apart.
const MINOR_LABEL_SPACING_PX = 24;
const MIN_GRID_MINOR_SPACING_PX = 12;

type RulerModelInputs = {
    scale: ScaleLinear<number, number>;
    scrollLeft: number;
    viewportWidth: number;
    contentWidth: number;
    tickPadPx: number;
};

/** Tick placement + label formatters, derived from scale/scroll/size — the inputs TimeRuler needs. */
export function useRulerModel({scale, scrollLeft, viewportWidth, contentWidth, tickPadPx}: RulerModelInputs) {
    const rulerTicks = useMemo<RulerTickModel>(
        () => computeRulerTicks(
            scale,
            {scrollLeft, viewportWidth, contentWidth},
            tickPadPx,
            {
                targetPixelsPerTick: TIMELINE_SCALE.targetPixelsPerTick,
                minTickCount: TIMELINE_SCALE.minTickCount,
                maxTickCount: TIMELINE_SCALE.maxTickCount,
            },
        ),
        [scale, scrollLeft, viewportWidth, contentWidth, tickPadPx],
    );

    const formatTick = useMemo(
        () => createTickFormatter(rulerTicks.step, rulerTicks.unit),
        [rulerTicks.step, rulerTicks.unit],
    );
    const formatMinorTick = useMemo(
        () => createMinorTickFormatter(rulerTicks.minorStep, rulerTicks.unit),
        [rulerTicks.minorStep, rulerTicks.unit],
    );
    const labelMinors = rulerTicks.minorSpacingPx >= MINOR_LABEL_SPACING_PX;
    const gridMinorTicks = useMemo(
        () => rulerTicks.minorSpacingPx >= MIN_GRID_MINOR_SPACING_PX
            ? rulerTicks.minors.map(({value}) => value)
            : [],
        [rulerTicks],
    );

    return {rulerTicks, formatTick, formatMinorTick, labelMinors, gridMinorTicks};
}
