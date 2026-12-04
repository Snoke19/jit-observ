import {layoutMajorTickLabels, type RulerTickModel} from "@/features/workbench/methods/details/view/timeline/ruler.ts";
import type {ScaleLinear} from "d3";
import {useMemo} from "react";
import {cn} from "cn";
import {TimelineCrosshair} from "@/features/workbench/methods/details/view/timeline/TimelineCrosshair.tsx";
import {RULER_HEIGHT_PX} from "@/features/workbench/methods/details/view/timeline/const.ts";

const MINOR_LABEL_MAJOR_GAP_PX = 30;
const MINOR_LABEL_CHAR_WIDTH_PX = 5;
const MINOR_LABEL_GAP_PX = 4;

type TimeRulerProps = {
    model: RulerTickModel;
    scale: ScaleLinear<number, number>;
    formatTick: (value: number) => string;
    formatMinorTick: (value: number) => string;
    labelMinors: boolean;
    scrollLeft: number;
    viewportWidth: number;
    crosshair: { x: number; label: string } | null;
};

function nearMajorLabel(x: number, intervals: { leftPx: number; rightPx: number }[]): boolean {
    let low = 0;
    let high = intervals.length;
    while (low < high) {
        const middle = (low + high) >>> 1;
        if (intervals[middle].rightPx + MINOR_LABEL_MAJOR_GAP_PX < x) low = middle + 1;
        else high = middle;
    }
    return low < intervals.length && intervals[low].leftPx - MINOR_LABEL_MAJOR_GAP_PX <= x;
}

export function TimeRuler({
                              model,
                              scale,
                              formatTick,
                              formatMinorTick,
                              labelMinors,
                              scrollLeft,
                              viewportWidth,
                              crosshair,
                          }: TimeRulerProps) {
    const minorPositions = useMemo(
        () => model.minors
            .map(({value, mid}) => ({value, mid, x: scale(value)}))
            .filter(({x}) => Number.isFinite(x)),
        [model.minors, scale],
    );
    const majorPositions = useMemo(
        () => model.majors
            .map(value => ({value, x: scale(value)}))
            .filter(({x}) => Number.isFinite(x)),
        [model.majors, scale],
    );
    const majorLabels = useMemo(
        () => layoutMajorTickLabels(model.majors, scale, formatTick, scrollLeft, viewportWidth),
        [model.majors, scale, formatTick, scrollLeft, viewportWidth],
    );
    const majorLabelIntervals = useMemo(
        () => majorLabels.map(({leftPx, widthPx, align}) => {
            const left = align === 'left' ? leftPx : align === 'right' ? leftPx - widthPx : leftPx - widthPx / 2;
            return {leftPx: left, rightPx: left + widthPx};
        }),
        [majorLabels],
    );
    const minorLabels = useMemo(() => {
        if (!labelMinors) return [];
        const leftEdge = scrollLeft;
        const rightEdge = scrollLeft + viewportWidth;
        const kept: { value: number; x: number }[] = [];
        let previousEnd = -Infinity;
        for (const {value, x} of minorPositions) {
            if (nearMajorLabel(x, majorLabelIntervals)) continue;
            const halfWidth = formatMinorTick(value).length * MINOR_LABEL_CHAR_WIDTH_PX / 2;
            if (x - halfWidth < leftEdge || x + halfWidth > rightEdge) continue;
            if (x - halfWidth < previousEnd + MINOR_LABEL_GAP_PX) continue;
            kept.push({value, x});
            previousEnd = x + halfWidth;
        }
        return kept;
    }, [labelMinors, minorPositions, majorLabelIntervals, formatMinorTick, scrollLeft, viewportWidth]);

    return (
        <div
            role="group"
            aria-label="Elapsed log time ruler"
            className="sticky top-0 z-10 border-b border-border bg-muted"
            style={{height: RULER_HEIGHT_PX}}
        >
            <div className="relative h-full overflow-hidden">
                {minorPositions.map(({value, mid, x}) => (
                    <div
                        key={value}
                        className={cn(
                            'absolute bottom-0 w-px',
                            mid ? 'h-2 bg-muted-foreground/45' : 'h-1.25 bg-muted-foreground/25',
                        )}
                        style={{left: x}}
                    />
                ))}
                {majorPositions.map(({value, x}) => (
                    <div key={value} className="absolute bottom-0 h-2.5 w-px bg-muted-foreground/60"
                         style={{left: x}}/>
                ))}
                {minorLabels.map(({value, x}) => (
                    <span key={`minor-label-${value}`}
                          className="absolute top-1 -translate-x-1/2 whitespace-nowrap text-[9px] tabular-nums text-muted-foreground/70 select-none"
                          style={{left: x}}
                    >
                        {formatMinorTick(value)}
                    </span>
                ))}
                {majorLabels.map(({value, leftPx, align}) => (
                    <div key={value} className="absolute top-1" style={{left: leftPx}}>
                            <span className={cn(
                                align === 'left' ? '' : align === 'right' ? '-translate-x-full' : '-translate-x-1/2',
                                'block whitespace-nowrap px-1 text-[10px] tabular-nums select-none',
                                value === 0 ? 'font-semibold text-foreground' : 'font-medium text-muted-foreground',
                            )}>
                                {formatTick(value)}
                            </span>
                    </div>
                ))}
                {crosshair && (
                    <TimelineCrosshair
                        variant="ruler"
                        x={crosshair.x}
                        label={crosshair.label}
                        scrollLeft={scrollLeft}
                        viewportWidth={viewportWidth}
                    />
                )}
            </div>
        </div>
    );
}