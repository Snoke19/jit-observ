import type {RefObject} from 'react';
import {memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {scaleLinear} from 'd3';
import {cn} from 'cn';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip.tsx';
import {computeDomainMax, computeInterval, maxZoomForWidth, validSeconds} from '../../hooks/intervalGeometry.ts';
import type {Attempt} from './types.ts';
import {AttemptList} from './AttemptList.tsx';
import {ROW_HEIGHT, ROW_HEIGHT_PX, RULER_HEIGHT, RULER_HEIGHT_PX} from './const.ts';
import {EmptyState} from './EmptyState.tsx';
import {
    computeRulerTicks,
    createMinorTickFormatter,
    createTickFormatter,
    layoutMajorTickLabels,
    type RulerTickModel,
} from './ruler.ts';
import {attemptTooltip} from './attemptTooltip.ts';

type MethodTimelineProps = {
    entries: CompilationTimelineEntry[];
};

const BAR_HEIGHT = 'h-1.5';
const WHEEL_ZOOM_SENSITIVITY = 0.0022;
const WHEEL_LINE_PIXELS = 16;
const WHEEL_PAGE_PIXELS = 400;
const WHEEL_MAX_DELTA = 200;
// Browsers cap element widths (Chrome ~33.5M px, Firefox ~17.9M, Safari ~16.7M);
// past that the layout silently breaks, so the track width is hard-capped.
const MAX_CONTENT_WIDTH_PX = 16_000_000;
// Extra ticks generated on each side of the viewport so labels don't pop in
// during fast scrolls (tick state updates one frame behind the scroll).
const TICK_PAD_PX = 48;
// Gradation: minor ruler marks get their own numeric labels once wide enough,
// and extend into the chart as faint grid lines once comfortably readable.
const MINOR_LABEL_SPACING_PX = 48;
const MIN_GRID_MINOR_SPACING_PX = 12;
// Don't print a minor label within this distance of a major label.
const MINOR_LABEL_MAJOR_GAP_PX = 30;
const ZOOM_BUTTON_CLASS = 'flex h-6 items-center justify-center rounded-md border border-border '
    + 'bg-background text-sm leading-none text-muted-foreground transition-colors select-none '
    + 'hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 '
    + 'focus-visible:ring-ring disabled:pointer-events-none disabled:opacity-40';

/**
 * All the tunable "feel" knobs for the timeline's horizontal scale, in one
 * place. Adjust freely — nothing elsewhere in the file hardcodes these.
 */
const TIMELINE_SCALE = {
    /**
     * Zoom is a multiplier on the track's natural (100%) width. Kept >= 1:
     * contentWidth assumes zoom only grows the track. The absolute ceiling
     * is MAX_CONTENT_WIDTH_PX, enforced via maxZoomForWidth at every zoom
     * write so the readout always matches the rendered scale.
     */
    minZoom: 1,
    maxZoom: 4096,
    /** Multiplier applied per +/- click. */
    zoomStepFactor: 1.5,
    /** D3 picks a "nice" tick count near this target; it won't be exact. */
    targetPixelsPerTick: 80,
    /** Tick budget is per *viewport*, not per track — small on purpose. */
    minTickCount: 2,
    maxTickCount: 40,
};

function attemptKey(entry: CompilationTimelineEntry, index: number): string {
    return entry.compileId === null ? `attempt-${index}` : entry.compileId;
}

/** Normalizes a wheel event's deltas to pixels regardless of deltaMode. */
function wheelDeltaPixels(event: WheelEvent): { x: number; y: number } {
    const unit = event.deltaMode === WheelEvent.DOM_DELTA_LINE ? WHEEL_LINE_PIXELS
        : event.deltaMode === WheelEvent.DOM_DELTA_PAGE ? WHEEL_PAGE_PIXELS : 1;
    return {x: event.deltaX * unit, y: event.deltaY * unit};
}

function wheelZoomFactor(event: WheelEvent): number {
    const {y} = wheelDeltaPixels(event);
    const delta = Math.max(-WHEEL_MAX_DELTA, Math.min(WHEEL_MAX_DELTA, y));
    return Math.exp(-delta * WHEEL_ZOOM_SENSITIVITY);
}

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

function useContainerSize<T extends HTMLElement>(): [RefObject<T | null>, { width: number; height: number }] {
    const ref = useRef<T>(null);
    const [size, setSize] = useState({width: 0, height: 0});

    useLayoutEffect(() => {
        const el = ref.current;
        if (!el) return;

        // Bail out on identical sizes: ResizeObserver fires once immediately
        // after observe(), which would otherwise duplicate the initial set.
        const update = (width: number, height: number) => {
            setSize(prev => (prev.width === width && prev.height === height ? prev : {width, height}));
        };
        update(el.clientWidth, el.clientHeight);
        if (typeof ResizeObserver === 'undefined') return;
        const observer = new ResizeObserver(([entry]) => {
            if (entry) update(entry.contentRect.width, entry.contentRect.height);
        });
        observer.observe(el);
        return () => observer.disconnect();
    }, []);

    return [ref, size];
}

export default function MethodTimeline({entries}: MethodTimelineProps) {
    const attempts = useMemo<Attempt[]>(
        () => entries.map((entry, index) => ({
            key: attemptKey(entry, index),
            entry,
        })),
        [entries],
    );

    const [zoom, setZoom] = useState(TIMELINE_SCALE.minZoom);
    const [viewportWidth, setViewportWidth] = useState(0);
    const zoomRef = useRef(TIMELINE_SCALE.minZoom);
    const frameRef = useRef<HTMLDivElement>(null);
    const viewportRef = useRef<HTMLDivElement>(null);
    const scaleRef = useRef<ScaleLinear<number, number> | null>(null);
    const zoomAnchorRef = useRef<{ time: number; viewportX: number } | null>(null);
    const listRef = useRef<HTMLDivElement>(null);

    const handleZoom = useCallback((factor: number, clientX?: number) => {
        const viewport = viewportRef.current;
        // Clamp against the browser-safe width too, so zoom can never grow
        // past the actually rendered scale (contentWidth caps at
        // MAX_CONTENT_WIDTH_PX and the readout prints zoom * 100).
        const maxZoom = maxZoomForWidth(
            viewport ? viewport.clientWidth : 0,
            TIMELINE_SCALE.maxZoom,
            MAX_CONTENT_WIDTH_PX,
        );
        const nextZoom = Math.min(
            Math.max(TIMELINE_SCALE.minZoom, maxZoom),
            Math.max(TIMELINE_SCALE.minZoom, zoomRef.current * factor),
        );
        if (nextZoom === zoomRef.current) return;

        const scale = scaleRef.current;
        if (viewport && scale) {
            const viewportX = clientX === undefined
                ? Math.max(0, viewport.clientWidth / 2)
                : Math.max(0, Math.min(viewport.clientWidth, clientX - viewport.getBoundingClientRect().left));
            zoomAnchorRef.current = {
                time: Math.max(0, scale.invert(viewport.scrollLeft + viewportX)),
                viewportX,
            };
        } else {
            zoomAnchorRef.current = null;
        }

        zoomRef.current = nextZoom;
        setZoom(nextZoom);
    }, []);

    useLayoutEffect(() => {
        const maxZoom = Math.max(
            TIMELINE_SCALE.minZoom,
            maxZoomForWidth(viewportWidth, TIMELINE_SCALE.maxZoom, MAX_CONTENT_WIDTH_PX),
        );
        const nextZoom = Math.min(zoomRef.current, maxZoom);
        if (nextZoom !== zoomRef.current) {
            zoomRef.current = nextZoom;
            setZoom(nextZoom);
        }
    }, [viewportWidth]);

    const syncListPosition = useCallback(() => {
        const list = listRef.current;
        const viewport = viewportRef.current;
        if (list && viewport) {
            list.style.transform = `translateY(${-viewport.scrollTop}px)`;
        }
    }, []);

    // React registers wheel listeners as passive, so preventDefault() needs a
    // native non-passive listener. Attached to the whole frame (not just the
    // track) so Ctrl+wheel over the attempt list zooms the timeline instead of
    // the browser page, and plain wheel over the non-scrollable list scrolls
    // the track — via real scrolls, so onScroll stays the single sync path.
    useEffect(() => {
        const frame = frameRef.current;
        if (!frame) return;

        const handleWheel = (event: WheelEvent) => {
            if (event.ctrlKey || event.metaKey) {
                event.preventDefault();
                handleZoom(wheelZoomFactor(event), event.clientX);
                return;
            }
            const viewport = viewportRef.current;
            if (!viewport) return;
            if (event.target instanceof Node && viewport.contains(event.target)) return; // native scrolling

            const {x, y} = wheelDeltaPixels(event);
            if (x === 0 && y === 0) return;
            event.preventDefault();
            if (event.shiftKey) {
                viewport.scrollLeft += y || x;
            } else {
                viewport.scrollTop += y;
                viewport.scrollLeft += x;
            }
        };
        frame.addEventListener('wheel', handleWheel, {passive: false});
        return () => frame.removeEventListener('wheel', handleWheel);
    }, [handleZoom]);

    // Layout effect (not passive) so the corrected scroll position lands
    // before paint — no visible jump. Child layout effects run first, so
    // scaleRef already holds the scale for the new zoom here.
    useLayoutEffect(() => {
        const anchor = zoomAnchorRef.current;
        const viewport = viewportRef.current;
        const scale = scaleRef.current;
        if (anchor && viewport && scale) {
            viewport.scrollLeft = Math.max(
                0,
                Math.min(scale(anchor.time) - anchor.viewportX, viewport.scrollWidth - viewport.clientWidth),
            );
        }
        zoomAnchorRef.current = null;
    }, [zoom]);

    // Align the list on mount and whenever the row set changes (e.g. a
    // browser-restored scrollTop that never produced a scroll event).
    useLayoutEffect(() => {
        syncListPosition();
    }, [attempts, syncListPosition]);

    return (
        <section className="rounded-[14px] border border-border bg-card p-5 text-card-foreground">
            <div className="flex items-center justify-between gap-2">
                <h2 className="font-semibold">Method compilation timeline</h2>
                {attempts.length > 0 && (
                    <div role="group" aria-label="Zoom controls" className="flex items-center gap-1">
                        <button
                            type="button"
                            aria-label="Zoom out"
                            title="Zoom out (Ctrl+scroll)"
                            disabled={zoom <= TIMELINE_SCALE.minZoom}
                            onClick={() => handleZoom(1 / TIMELINE_SCALE.zoomStepFactor)}
                            className={cn(ZOOM_BUTTON_CLASS, 'w-6')}
                        >
                            −
                        </button>
                        <button
                            type="button"
                            aria-label="Reset zoom to 100%"
                            title="Reset zoom to 100%"
                            disabled={zoom <= TIMELINE_SCALE.minZoom}
                            onClick={() => handleZoom(TIMELINE_SCALE.minZoom / zoomRef.current)}
                            className={cn(ZOOM_BUTTON_CLASS, 'w-14 text-[11px] tabular-nums')}
                        >
                            {Math.round(zoom * 1000) / 10}%
                        </button>
                        <button
                            type="button"
                            aria-label="Zoom in"
                            title="Zoom in (Ctrl+scroll)"
                            disabled={zoom >= maxZoomForWidth(
                                viewportWidth,
                                TIMELINE_SCALE.maxZoom,
                                MAX_CONTENT_WIDTH_PX,
                            )}
                            onClick={() => handleZoom(TIMELINE_SCALE.zoomStepFactor)}
                            className={cn(ZOOM_BUTTON_CLASS, 'w-6')}
                        >
                            +
                        </button>
                    </div>
                )}
            </div>

            <div ref={frameRef} className="mt-3 flex max-h-96 overflow-hidden rounded-[10px] border border-border">
                {attempts.length === 0 ? <EmptyState/> : (
                    <>
                        <AttemptList attempts={attempts} listRef={listRef}/>
                        <TimelineTrack
                            attempts={attempts}
                            onScroll={syncListPosition}
                            viewportRef={viewportRef}
                            scaleRef={scaleRef}
                            zoom={zoom}
                            onViewportWidthChange={setViewportWidth}
                        />
                    </>
                )}
            </div>
        </section>
    );
}

type TimelineTrackProps = {
    attempts: Attempt[];
    onScroll: () => void;
    viewportRef: RefObject<HTMLDivElement | null>;
    scaleRef: RefObject<ScaleLinear<number, number> | null>;
    zoom: number;
    onViewportWidthChange: (width: number) => void;
};

function TimelineTrack({attempts, onScroll, viewportRef, scaleRef, zoom, onViewportWidthChange}: TimelineTrackProps) {
    const PLOT_PADDING_RIGHT_PX = 24;

    const [containerRef, containerSize] = useContainerSize<HTMLDivElement>();
    const [scrollLeft, setScrollLeft] = useState(0);
    const scrollRafRef = useRef<number | null>(null);

    // Stable merged ref: an inline callback would be detached/reattached on
    // every render.
    const setElement = useCallback((element: HTMLDivElement | null) => {
        containerRef.current = element;
        viewportRef.current = element;
    }, [containerRef, viewportRef]);

    useLayoutEffect(() => {
        onViewportWidthChange(containerSize.width);
    }, [containerSize.width, onViewportWidthChange]);

    // List sync stays imperative (every event); ruler tick state updates at
    // most once per frame so fast scrolling doesn't queue up re-renders.
    const handleScroll = useCallback(() => {
        onScroll();
        if (scrollRafRef.current !== null) return;
        scrollRafRef.current = requestAnimationFrame(() => {
            scrollRafRef.current = null;
            const viewport = viewportRef.current;
            if (viewport) setScrollLeft(viewport.scrollLeft);
        });
    }, [onScroll, viewportRef]);

    useEffect(() => () => {
        if (scrollRafRef.current !== null) cancelAnimationFrame(scrollRafRef.current);
    }, []);

    const effectiveDomainMax = useMemo(
        () => computeDomainMax(attempts.map(({entry}) => entry)),
        [attempts],
    );

    const baseWidth = containerSize.width > 0 ? containerSize.width : 1;
    // zoom is clamped to >= TIMELINE_SCALE.minZoom (1) wherever it's set and to
    // maxZoomForWidth() at every write, so this only grows the track; the hard
    // cap here is the final safety net for post-zoom window resizes.
    const contentWidth = Math.min(MAX_CONTENT_WIDTH_PX, Math.floor(baseWidth * zoom));

    const rowsHeight = attempts.length * ROW_HEIGHT_PX;
    // Same idea vertically: a handful of rows shouldn't leave the right
    // pane shorter than the visible, bordered area on the left.
    const availableRowsHeight = Math.max(0, containerSize.height - RULER_HEIGHT_PX);
    const contentHeight = Math.max(rowsHeight, availableRowsHeight);

    const scale = useMemo<ScaleLinear<number, number>>(
        () => scaleLinear().domain([0, effectiveDomainMax])
            .range(effectiveDomainMax > 0
                ? [0, Math.max(1, contentWidth - PLOT_PADDING_RIGHT_PX)]
                : [0, 0]),
        [effectiveDomainMax, contentWidth],
    );
    useLayoutEffect(() => {
        scaleRef.current = scale;
    }, [scale, scaleRef]);

    // Major ticks for the *visible window* only, so their pixel spacing stays
    // proportional (~targetPixelsPerTick) at every zoom level, plus a ruler
    // gradation of minor/mid marks between them. Both adapt continuously as
    // you zoom: 5 s majors -> 500 ms -> 50 ms -> 5 ms ... with tenths,
    // quarters or fifths in between, exactly like a measuring instrument.
    const rulerTicks = useMemo<RulerTickModel>(
        () => computeRulerTicks(
            scale,
            {scrollLeft, viewportWidth: containerSize.width, contentWidth},
            TICK_PAD_PX,
            {
                targetPixelsPerTick: TIMELINE_SCALE.targetPixelsPerTick,
                minTickCount: TIMELINE_SCALE.minTickCount,
                maxTickCount: TIMELINE_SCALE.maxTickCount,
            },
        ),
        [scale, scrollLeft, containerSize.width, contentWidth],
    );

    const formatTick = useMemo(() => createTickFormatter(rulerTicks.step), [rulerTicks.step]);
    const formatMinorTick = useMemo(
        () => createMinorTickFormatter(rulerTicks.minorStep, rulerTicks.step),
        [rulerTicks.minorStep, rulerTicks.step],
    );
    const labelMinors = rulerTicks.minorSpacingPx >= MINOR_LABEL_SPACING_PX;
    const gridMinorTicks = useMemo(
        () => rulerTicks.minorSpacingPx >= MIN_GRID_MINOR_SPACING_PX
            ? rulerTicks.minors.map(({value}) => value)
            : [],
        [rulerTicks],
    );

    return (
        <div ref={setElement}
             role="region"
             aria-label="Compilation timeline track"
             tabIndex={0}
             className="min-w-0 flex-1 overflow-auto overscroll-contain focus-visible:outline-none focus-visible:ring-2
             focus-visible:ring-inset focus-visible:ring-ring"
             onScroll={handleScroll}
        >
            <div style={{width: contentWidth}}>
                <TimeRuler
                    model={rulerTicks}
                    scale={scale}
                    formatTick={formatTick}
                    formatMinorTick={formatMinorTick}
                    labelMinors={labelMinors}
                    scrollLeft={scrollLeft}
                    viewportWidth={containerSize.width || contentWidth}
                />
                <div className="relative" style={{height: contentHeight}}>
                    <GridLines ticks={rulerTicks.majors} minorTicks={gridMinorTicks} scale={scale}/>
                    {attempts.map(({key, entry}) => (
                        <TimelineRow key={key} entry={entry} scale={scale} maxPx={contentWidth}/>
                    ))}
                </div>
            </div>
        </div>
    );
}

type TimeRulerProps = {
    model: RulerTickModel;
    scale: ScaleLinear<number, number>;
    formatTick: (value: number) => string;
    formatMinorTick: (value: number) => string;
    labelMinors: boolean;
    scrollLeft: number;
    viewportWidth: number;
};

function TimeRuler({
                       model,
                       scale,
                       formatTick,
                       formatMinorTick,
                       labelMinors,
                       scrollLeft,
                       viewportWidth,
                   }: TimeRulerProps) {
    const majorLabels = useMemo(
        () => layoutMajorTickLabels(model.majors, scale, formatTick, scrollLeft, viewportWidth),
        [model.majors, scale, formatTick, scrollLeft, viewportWidth],
    );
    const majorLabelIntervals = useMemo(
        () => majorLabels.map(({leftPx, widthPx, align}) => {
            const left = align === 'left' ? leftPx : align === 'right' ? leftPx - widthPx : leftPx - widthPx / 2;
            return {leftPx: left, rightPx: left + widthPx};
        }).sort((a, b) => a.leftPx - b.leftPx),
        [majorLabels],
    );
    const minorLabels = useMemo(
        () => labelMinors ? model.minors.filter(({value}) => {
            const x = scale(value);
            return Number.isFinite(x) && !nearMajorLabel(x, majorLabelIntervals);
        }) : [],
        [labelMinors, model.minors, scale, majorLabelIntervals],
    );

    return (
        <div
            role="group"
            aria-label="Elapsed log time ruler"
            className={cn('sticky top-0 z-10 border-b border-border bg-muted', RULER_HEIGHT)}
        >
            <div className="relative h-full overflow-hidden">
                {model.minors.map(({value, mid}) => (
                    Number.isFinite(scale(value)) && (
                        <div
                            key={value}
                            className={cn(
                                'absolute bottom-0 w-px',
                                mid ? 'h-2 bg-muted-foreground/45' : 'h-1.25 bg-muted-foreground/25',
                            )}
                            style={{left: scale(value)}}
                        />
                    )
                ))}
                {model.majors.map(tick => (
                    Number.isFinite(scale(tick)) && (
                        <div key={tick} className="absolute bottom-0 h-2.5 w-px bg-muted-foreground/60"
                             style={{left: scale(tick)}}/>
                    )
                ))}
                {minorLabels.map(({value}) => {
                    const x = scale(value);
                    return (
                        <span key={`minor-label-${value}`}
                              className="absolute top-1 -translate-x-1/2 whitespace-nowrap text-[9px] tabular-nums text-muted-foreground/70 select-none"
                              style={{left: x}}
                        >
                            {formatMinorTick(value)}
                        </span>
                    );
                })}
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
            </div>
        </div>
    );
}

type GridLinesProps = {
    ticks: number[];
    minorTicks: number[];
    scale: ScaleLinear<number, number>;
};

function GridLines({ticks, minorTicks, scale}: GridLinesProps) {
    return (
        <div className="pointer-events-none absolute inset-0 overflow-hidden">
            {minorTicks.map(value => (
                Number.isFinite(scale(value)) && (
                    <div
                        key={`minor-${value}`}
                        className="absolute inset-y-0 w-px bg-border/15"
                        style={{left: scale(value)}}
                    />
                )
            ))}
            {ticks.map(tick => (
                Number.isFinite(scale(tick)) && (
                    <div
                        key={tick}
                        className={cn('absolute inset-y-0 w-px', tick === 0 ? 'bg-border' : 'bg-border/40')}
                        style={{left: scale(tick)}}
                    />
                )
            ))}
        </div>
    );
}

type TimelineRowProps = {
    entry: CompilationTimelineEntry;
    scale: ScaleLinear<number, number>;
    maxPx: number;
};

const TimelineRow = memo(function TimelineRow({entry, scale, maxPx}: TimelineRowProps) {
    return (
        <div className={cn(
            'relative overflow-hidden border-b border-border/70 transition-colors last:border-0 hover:bg-muted/30',
            ROW_HEIGHT,
        )}
        >
            <CompilationBars entry={entry} scale={scale} maxPx={maxPx}/>
        </div>
    );
});

type CompilationBarsProps = {
    entry: CompilationTimelineEntry;
    scale: ScaleLinear<number, number>;
    maxPx: number;
};

function CompilationBars({entry, scale, maxPx}: CompilationBarsProps) {
    const queueWait = computeInterval(entry.queuedSeconds, entry.compileStartSeconds, scale, maxPx);
    const execution = computeInterval(entry.compileStartSeconds, entry.methodEmitSeconds, scale, maxPx);
    const markerTime = validSeconds(entry.compileStartSeconds)
        ?? validSeconds(entry.queuedSeconds)
        ?? validSeconds(entry.methodEmitSeconds);
    const markerPx = markerTime === null ? null : scale(markerTime);
    const markerVisible = markerPx !== null && Number.isFinite(markerPx) && markerPx >= 0 && markerPx < maxPx;

    if (!queueWait && !execution && !markerVisible) return null;

    const executionClass = entry.stale ? 'bg-muted-foreground/45'
        : entry.failed ? 'bg-destructive/70' : 'bg-chart-1';
    const tooltip = attemptTooltip(entry);
    const description = `Compilation ${entry.compileId ?? 'attempt'}${entry.failed ? ', failed' : ''}`
        + `${entry.stale ? ', stale' : ''}`;

    return (
        <div
            className="pointer-events-none absolute inset-0"
            data-outcome={entry.stale ? 'stale' : entry.failed ? 'failed' : 'normal'}
        >
            {queueWait && (
                <div
                    data-phase="queue-wait"
                    className={cn('absolute top-1/2 -translate-y-1/2 rounded-sm bg-warning/45', BAR_HEIGHT)}
                    style={{left: queueWait.startPx, width: queueWait.widthPx}}
                />
            )}
            {execution && (
                <div
                    data-phase="execution"
                    className={cn('absolute top-1/2 -translate-y-1/2 rounded-sm', executionClass, BAR_HEIGHT)}
                    style={{left: execution.startPx, width: execution.widthPx}}
                />
            )}
            {tooltip && queueWait && (
                <IntervalTooltipTarget
                    interval={queueWait}
                    maxPx={maxPx}
                    phase="queue-wait"
                    description={`${description}, queue wait details`}
                    tooltip={tooltip}
                />
            )}
            {tooltip && execution && (
                <IntervalTooltipTarget
                    interval={execution}
                    maxPx={maxPx}
                    phase="execution"
                    description={`${description}, execution details`}
                    tooltip={tooltip}
                />
            )}
            {tooltip && !queueWait && !execution && markerVisible && markerPx !== null && (
                <IntervalTooltipTarget
                    interval={{startPx: markerPx, widthPx: 1}}
                    maxPx={maxPx}
                    phase="event-marker"
                    description={`${description}, timestamp details`}
                    tooltip={tooltip}
                />
            )}
        </div>
    );
}

function IntervalTooltipTarget({
                                   interval,
                                   maxPx,
                                   phase,
                                   description,
                                   tooltip,
                               }: {
    interval: { startPx: number; widthPx: number };
    maxPx: number;
    phase: string;
    description: string;
    tooltip: string;
}) {
    const width = Math.min(maxPx, Math.max(8, interval.widthPx));
    const left = Math.max(0, Math.min(maxPx - width, interval.startPx + (interval.widthPx - width) / 2));
    return (
        <Tooltip>
            <TooltipTrigger
                render={<button
                    type="button"
                    aria-label={description}
                    data-tooltip-phase={phase}
                    className="pointer-events-auto absolute top-1/2 z-10 h-4 -translate-y-1/2 cursor-help rounded-sm
                    bg-transparent focus-visible:outline focus-visible:outline-ring"
                    style={{left, width}}
                />}
            />
            <TooltipContent className="whitespace-pre-line">{tooltip}</TooltipContent>
        </Tooltip>
    );
}