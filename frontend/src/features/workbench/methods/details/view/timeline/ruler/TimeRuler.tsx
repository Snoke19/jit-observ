import type {ScaleLinear} from "d3";
import {bisector} from "d3";
import {memo, useMemo} from "react";
import {cn} from "cn";
import {
    createMinorTickFormatter,
    createTickFormatter,
    layoutMajorTickLabels,
    type MajorTickLabel,
    type RulerTickModel
} from "./ruler.ts";

const MINOR_LABEL_MAJOR_GAP_PX = 30;
const MINOR_LABEL_CHAR_WIDTH_PX = 5.5;
const MINOR_LABEL_GAP_PX = 4;
const MINOR_LABEL_SPACING_PX = 24;

export type TimeRulerProps = {
    model: RulerTickModel;
    scale: ScaleLinear<number, number>;
    scrollLeft: number;
    viewportWidth: number;
    heightPx: number;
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
    anchorPx: number;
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

function toMajorLabelInterval({anchorPx, widthPx, align}: MajorTickLabel): MajorLabelInterval {
    const left = align === 'left' ? anchorPx : align === 'right' ? anchorPx - widthPx : anchorPx - widthPx / 2;
    return {leftPx: left, rightPx: left + widthPx};
}

const bisectRightPx = bisector((interval: MajorLabelInterval) => interval.rightPx).left;

/**
 * True when a minor label of the given half-width, centered at x, would come
 * within MINOR_LABEL_MAJOR_GAP_PX of any major label. Tests the label's full
 * extent (not just its center) so long minor labels can't slip past the guard
 * and overlap a major label.
 */
function nearMajorLabel(x: number, halfWidth: number, intervals: MajorLabelInterval[]): boolean {
    const low = bisectRightPx(intervals, x - halfWidth - MINOR_LABEL_MAJOR_GAP_PX);
    return low < intervals.length && intervals[low].leftPx - MINOR_LABEL_MAJOR_GAP_PX <= x + halfWidth;
}

const MinorTickMark = memo(
    function MinorTickMark({mid, x}: MinorTickMarkProps) {
        return <div className={minorTickMarkClasses(mid)} style={{left: Math.round(x)}}/>;
    }
);

const MajorTickMark = memo(
    function MajorTickMark({x}: { x: number }) {
        return (
            <div className="absolute bottom-0 h-2.5 w-px bg-muted-foreground/60" style={{left: Math.round(x)}}/>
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
    function MajorLabelItem({value, anchorPx, align, formatTick}: MajorLabelItemProps) {
        return (
            <div className="absolute top-1" style={{left: anchorPx}}>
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
                {labels.map(({value, anchorPx, align}) => (
                    <MajorLabelItem key={`major-label-${value}`} value={value} anchorPx={anchorPx} align={align}
                                    formatTick={formatTick}/>
                ))}
            </>
        );
    }
);

type RulerLabelInputs = {
    model: RulerTickModel;
    scale: ScaleLinear<number, number>;
    formatTick: (value: number) => string;
    formatMinorTick: (value: number) => string;
    labelMinors: boolean;
    scrollLeft: number;
    viewportWidth: number;
};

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
            .filter(({x}) => Number.isFinite(x))
            .sort((a, b) => a.x - b.x),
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
            const halfWidth = formatMinorTick(value).length * MINOR_LABEL_CHAR_WIDTH_PX / 2;
            if (nearMajorLabel(x, halfWidth, majorLabelIntervals)) continue;
            if (x - halfWidth < leftEdge || x + halfWidth > rightEdge) continue;
            if (x - halfWidth < previousEnd + MINOR_LABEL_GAP_PX) continue;
            kept.push({value, x});
            previousEnd = x + halfWidth;
        }
        return kept;
    }, [labelMinors, minorPositions, majorLabelIntervals, formatMinorTick, scrollLeft, viewportWidth]);

    return {minorPositions, majorPositions, majorLabels, minorLabels};
}

/**
 * The sticky time-ruler strip. Owns everything about *how* ticks are
 * formatted and labelled: unit-aware formatters, which minor ticks earn a
 * label, collision avoidance between major/minor labels. The only things it
 * takes from outside are *where* the ticks are (`model`, computed once by
 * useRulerModel and shared with TimelineGrid) plus the geometry needed to
 * place things in pixel space (`scale`, `scrollLeft`, `viewportWidth`).
 */
export const TimeRuler = memo(
    function TimeRulerImpl({model, scale, scrollLeft, viewportWidth, heightPx}: TimeRulerProps) {
        const formatTick = useMemo(
            () => createTickFormatter(model.step, model.unit),
            [model.step, model.unit],
        );
        const formatMinorTick = useMemo(
            () => createMinorTickFormatter(model.minorStep, model.unit),
            [model.minorStep, model.unit],
        );
        const labelMinors = model.minorSpacingPx >= MINOR_LABEL_SPACING_PX;

        const {minorPositions, majorPositions, majorLabels, minorLabels} = useRulerLabels({
            model, scale, formatTick, formatMinorTick, labelMinors, scrollLeft, viewportWidth,
        });

        return (
            <div role="group" className="sticky top-0 z-10 border-b border-border bg-muted"
                 style={{height: heightPx}}>
                <div className="relative h-full overflow-hidden">
                    <TickMarkList minors={minorPositions} majors={majorPositions}/>
                    <MinorLabelList labels={minorLabels} formatMinorTick={formatMinorTick}/>
                    <MajorLabelList labels={majorLabels} formatTick={formatTick}/>
                </div>
            </div>
        );
    }
);