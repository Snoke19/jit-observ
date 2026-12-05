import {
    layoutMajorTickLabels,
    type MajorTickLabel,
    type RulerTickModel
} from "@/features/workbench/methods/details/view/timeline/ruler.ts";
import type {ScaleLinear} from "d3";
import {memo, useMemo} from "react";
import {cn} from "cn";
import {TimelineCrosshair} from "@/features/workbench/methods/details/view/timeline/TimelineCrosshair.tsx";
import {RULER_HEIGHT_PX} from "@/features/workbench/methods/details/view/timeline/const.ts";

const MINOR_LABEL_MAJOR_GAP_PX = 30;
const MINOR_LABEL_CHAR_WIDTH_PX = 5;
const MINOR_LABEL_GAP_PX = 4;

type RulerLabelInputs = {
    model: RulerTickModel;
    scale: ScaleLinear<number, number>;
    formatTick: (value: number) => string;
    formatMinorTick: (value: number) => string;
    labelMinors: boolean;
    scrollLeft: number;
    viewportWidth: number;
};

type TimeRulerProps = RulerLabelInputs & {
    crosshair: { x: number; label: string } | null;
};

type PositionedTick = { value: number; x: number };
type PositionedMinorTick = PositionedTick & { mid: boolean };
type MajorLabelInterval = { leftPx: number; rightPx: number };

type TickMarkListProps = { minors: PositionedMinorTick[]; majors: PositionedTick[] };
type MinorTickMarkProps = { mid: boolean; x: number };

type MinorLabelListProps = { labels: PositionedTick[]; formatMinorTick: (value: number) => string };
type MinorLabelItemProps = { value: number; x: number; formatMinorTick: (value: number) => string };

type MajorLabelListProps = { labels: MajorTickLabel[]; formatTick: (value: number) => string };
type MajorLabelItemProps = {
    value: number;
    leftPx: number;
    align: MajorTickLabel['align'];
    formatTick: (value: number) => string;
};

function minorTickMarkClasses(mid: boolean): string {
    return cn(
        'absolute bottom-0 w-px',
        mid ? 'h-2 bg-muted-foreground/45' : 'h-1.25 bg-muted-foreground/25',
    );
}

function majorTickLabelClasses(value: number, align: MajorTickLabel['align']): string {
    return cn(
        align === 'left' ? '' : align === 'right' ? '-translate-x-full' : '-translate-x-1/2',
        'block whitespace-nowrap px-1 text-[10px] tabular-nums select-none',
        value === 0 ? 'font-semibold text-foreground' : 'font-medium text-muted-foreground',
    );
}

function toMajorLabelInterval({leftPx, widthPx, align}: MajorTickLabel): MajorLabelInterval {
    const left = align === 'left' ? leftPx : align === 'right' ? leftPx - widthPx : leftPx - widthPx / 2;
    return {leftPx: left, rightPx: left + widthPx};
}

function nearMajorLabel(x: number, intervals: MajorLabelInterval[]): boolean {
    let low = 0;
    let high = intervals.length;

    while (low < high) {
        const middle = (low + high) >>> 1;
        if (intervals[middle].rightPx + MINOR_LABEL_MAJOR_GAP_PX < x) low = middle + 1;
        else high = middle;
    }

    return low < intervals.length && intervals[low].leftPx - MINOR_LABEL_MAJOR_GAP_PX <= x;
}

const MinorTickMark = memo(
    function MinorTickMark({mid, x}: MinorTickMarkProps) {
        return <div aria-hidden="true" className={minorTickMarkClasses(mid)} style={{left: x}}/>;
    }
);

const MajorTickMark = memo(
    function MajorTickMark({x}: { x: number }) {
        return (
            <div
                aria-hidden="true"
                className="absolute bottom-0 h-2.5 w-px bg-muted-foreground/60"
                style={{left: x}}
            />
        );
    }
);

const TickMarkList = memo(
    function TickMarkList({minors, majors}: TickMarkListProps) {
        return (
            <>
                {minors.map(({value, mid, x}) => (
                    <MinorTickMark key={`minor-${value}`} mid={mid} x={x}/>
                ))}
                {majors.map(({value, x}) => (
                    <MajorTickMark key={`major-${value}`} x={x}/>
                ))}
            </>
        );
    }
);

const MinorLabelItem = memo(
    function MinorLabelItem({value, x, formatMinorTick}: MinorLabelItemProps) {
        return (
            <span
                className="absolute top-1 -translate-x-1/2 whitespace-nowrap text-[9px] tabular-nums text-muted-foreground/70 select-none"
                style={{left: x}}
            >
                {formatMinorTick(value)}
            </span>
        );
    }
);

const MinorLabelList = memo(
    function MinorLabelList({labels, formatMinorTick}: MinorLabelListProps) {
        return (
            <>
                {labels.map(({value, x}) => (
                    <MinorLabelItem key={`minor-label-${value}`} value={value} x={x} formatMinorTick={formatMinorTick}/>
                ))}
            </>
        );
    }
);

const MajorLabelItem = memo(
    function MajorLabelItem({value, leftPx, align, formatTick}: MajorLabelItemProps) {
        return (
            <div className="absolute top-1" style={{left: leftPx}}>
                <span className={majorTickLabelClasses(value, align)}>
                    {formatTick(value)}
                </span>
            </div>
        );
    }
);

const MajorLabelList = memo(
    function MajorLabelList({labels, formatTick}: MajorLabelListProps) {
        return (
            <>
                {labels.map(({value, leftPx, align}) => (
                    <MajorLabelItem key={`major-label-${value}`} value={value} leftPx={leftPx} align={align}
                                    formatTick={formatTick}/>
                ))}
            </>
        );
    }
);

/**
 * Positions minors/majors in pixel space and decides which minor labels
 * survive (not clipped, not colliding with a major label, not colliding
 * with each other). Kept separate from rendering so it's independently
 * testable without mounting React.
 */
function useRulerLabels({
                            model,
                            scale,
                            formatTick,
                            formatMinorTick,
                            labelMinors,
                            scrollLeft,
                            viewportWidth
                        }: RulerLabelInputs) {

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
        () => majorLabels.map(toMajorLabelInterval),
        [majorLabels],
    );

    const minorLabels = useMemo(() => {
        if (!labelMinors) return [];

        const leftEdge = scrollLeft;
        const rightEdge = scrollLeft + viewportWidth;
        const kept: PositionedTick[] = [];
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

    return {minorPositions, majorPositions, majorLabels, minorLabels};
}

export const TimeRuler = memo(
    function TimeRulerImpl(props: TimeRulerProps) {
        const {scrollLeft, viewportWidth, crosshair, formatTick, formatMinorTick} = props;
        const {minorPositions, majorPositions, majorLabels, minorLabels} = useRulerLabels(props);

        return (
            <div role="group" className="sticky top-0 z-10 border-b border-border bg-muted"
                 style={{height: RULER_HEIGHT_PX}}>
                <div className="relative h-full overflow-hidden">
                    <TickMarkList minors={minorPositions} majors={majorPositions}/>
                    <MinorLabelList labels={minorLabels} formatMinorTick={formatMinorTick}/>
                    <MajorLabelList labels={majorLabels} formatTick={formatTick}/>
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
);