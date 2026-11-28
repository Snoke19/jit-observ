import type {KeyboardEvent as ReactKeyboardEvent} from 'react';
import {useLayoutEffect, useMemo, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {axisBottom, select, ticks} from 'd3';
import {RotateCcw, ZoomIn, ZoomOut} from 'lucide-react';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {COMPILATION_KIND_LABELS} from '@/lib/api/types/compilationKind.ts';
import {COMPILER_LABELS} from '@/lib/api/types/compiler.ts';
import {LEVEL_META} from '@/lib/api/types/level.ts';
import {outcome} from './compilationOutcome.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {formatBytes, formatCount, formatLogSeconds, formatSeconds} from '@/lib/format.ts';
import {ScrollArea as ScrollAreaPrimitive} from '@base-ui/react/scroll-area';
import {Tooltip, TooltipTrigger} from '@/components/ui/tooltip.tsx';
import {Badge} from '@/components/ui/badge.tsx';
import {ScrollBar} from '@/components/ui/scroll-area.tsx';
import {cn} from 'cn';
import type {TimelineTooltipRow, TooltipClampProps} from './methodTimelineTooltips.tsx';
import {TimelineTooltipContent, TooltipBody} from './methodTimelineTooltips.tsx';
import {MIN_ZOOM, PLOT_PADDING_LEFT, useTimelineViewport} from './useTimelineViewport.ts';

type MethodTimelineProps = {
    entries: CompilationTimelineEntry[];
};

type TimelineRow = {
    entry: CompilationTimelineEntry;
    /** Position in the method's entry list (log order); the fallback id/label when compile_id is missing. */
    ordinal: number;
    key: string;
};

type PhaseId = 'queue-wait' | 'execution';

type TimelineEventId = 'queued' | 'task-start' | 'emit';

type TimelineInterval = {
    start: number;
    end: number;
};

/** Identifies the active event marker: one attempt plus which event of that attempt. */
type ActiveMarker = {
    attemptKey: string;
    event: TimelineEventId;
};

const ROW_HEIGHT = 44;
const AXIS_HEIGHT = 42;
// Width of the fixed "Compile attempt" label region left of the scroll area;
// the timeline starts at its right border.
const LABEL_WIDTH = 224;
// Marker focus: center the active event on a window of this fraction of the
// whole timeline range. A fraction yields the same moderate focus zoom (~20x)
// for any timeline length: the bars around the dot become clearly visible
// without being stretched to screen-width; MIN_ZOOM/MAX_ZOOM still clamp.
const FOCUS_WINDOW_FRACTION = 0.05;
// Below this true pixel width an interval bar is too faint to see, so it is
// drawn as a compact tick instead of being stretched to a false minimum bar
// width. Bars at or above it render at their exact geometric width.
const MIN_READABLE_BAR_PX = 2;
// Compact indicator for subpixel intervals: a thin full-opacity tick centered on
// the interval's true geometric location (taller than a bar, unlike an event marker).
const SHORT_TICK_WIDTH_PX = 2;
const SHORT_TICK_HEIGHT_PX = 14;
// Invisible per-interval hover target for the tooltip; wide bars are covered
// exactly, narrow ones get a minimum-size area around their true location.
const INTERVAL_HIT_MIN_WIDTH_PX = 16;
const INTERVAL_HIT_HEIGHT_PX = 24;

const PHASE_TITLES: Record<PhaseId, string> = {
    'queue-wait': 'Queue wait',
    execution: 'Compilation execution',
};

/** A timestamp usable for rendering: present, finite and non-negative. */
function validSeconds(value: number | null): number | null {
    return value !== null && Number.isFinite(value) && value >= 0 ? value : null;
}

function eventTimes(entry: CompilationTimelineEntry): number[] {
    return [validSeconds(entry.queuedSeconds), validSeconds(entry.compileStartSeconds), validSeconds(entry.methodEmitSeconds)]
        .filter((time): time is number => time !== null);
}

/**
 * Chronological sort key: the earliest valid queue/start timestamp. Attempts
 * without a usable queue or start timestamp sort last, in log order.
 */
function chronologicalKey(entry: CompilationTimelineEntry): number {
    const queued = validSeconds(entry.queuedSeconds);
    const start = validSeconds(entry.compileStartSeconds);
    if (queued !== null && start !== null) return Math.min(queued, start);
    return queued ?? start ?? Number.POSITIVE_INFINITY;
}

function attemptKey(entry: CompilationTimelineEntry, ordinal: number): string {
    return entry.compileId === null ? `attempt-${ordinal}` : entry.compileId;
}

function attemptDisplay(entry: CompilationTimelineEntry, ordinal: number): string {
    return entry.compileId === null ? `Attempt ${ordinal + 1}` : `#${entry.compileId}`;
}

function compilerText(entry: CompilationTimelineEntry): string {
    return entry.compiler === null ? '—' : COMPILER_LABELS[entry.compiler];
}

function kindText(entry: CompilationTimelineEntry): string {
    return entry.compilationKind === null ? '—' : COMPILATION_KIND_LABELS[entry.compilationKind];
}

function levelText(entry: CompilationTimelineEntry): string {
    return entry.level === null ? '—' : LEVEL_META[entry.level].label;
}

function eventTooltipRows(
    entry: CompilationTimelineEntry,
    display: string,
    time: number,
    extra: TimelineTooltipRow | null,
): TimelineTooltipRow[] {
    const rows: TimelineTooltipRow[] = [
        {label: 'Compile', value: display},
        {label: 'Time', value: formatLogSeconds(time)},
        {label: 'Compiler', value: compilerText(entry)},
        {label: 'Kind', value: kindText(entry)},
        {label: 'Level', value: levelText(entry)},
    ];
    if (extra !== null) rows.push(extra);
    if (entry.failureReason !== null) rows.push({label: 'Failure', value: entry.failureReason});
    return rows;
}

function intervalTooltipRows(entry: CompilationTimelineEntry, start: number, end: number): TimelineTooltipRow[] {
    const rows: TimelineTooltipRow[] = [
        {label: 'Start', value: formatLogSeconds(start)},
        {label: 'End', value: formatLogSeconds(end)},
        {label: 'Duration', value: formatSeconds(end - start)},
    ];
    if (entry.failureReason !== null) rows.push({label: 'Failure', value: entry.failureReason});
    return rows;
}

/**
 * The rendered [start, end] of one interval phase, or null when the phase has
 * missing, invalid or inverted endpoints. Single source of truth for drawing.
 */
function phaseInterval(entry: CompilationTimelineEntry, phase: PhaseId): TimelineInterval | null {
    if (phase === 'queue-wait') {
        const queued = validSeconds(entry.queuedSeconds);
        const start = validSeconds(entry.compileStartSeconds);
        return queued !== null && start !== null && start >= queued ? {start: queued, end: start} : null;
    }
    const start = validSeconds(entry.compileStartSeconds);
    const emit = validSeconds(entry.methodEmitSeconds);
    return start !== null && emit !== null && emit >= start ? {start, end: emit} : null;
}

const zoomPercentFormatter = new Intl.NumberFormat('en-US', {
    maximumSignificantDigits: 3,
});

const axisNumberFormatter = new Intl.NumberFormat('en-US', {
    maximumSignificantDigits: 4,
});

function formatAxisTick(value: number, tickStep: number, zoom: number): string {
    // Keep one unit across the entire axis. Start in seconds on the initial view
    // and only switch down to milliseconds when zoomed in (or at sub-ms steps).
    if (tickStep < 1 && (zoom > 1 || tickStep < 0.001)) {
        return `${axisNumberFormatter.format(value * 1000)} ms`;
    }
    if (tickStep >= 60) {
        return `${axisNumberFormatter.format(value / 60)} min`;
    }
    return formatLogSeconds(value);
}

/**
 * Renders the time axis ticks into the D3-owned axis group: axisBottom builds
 * the tick lines and labels from the D3-generated visible ticks, and a chained
 * pass adapts them to the timeline's look (mono 10px muted label with its
 * baseline above the tick line, border-colored tick line running down to the
 * axis bottom; the full-width baseline itself stays React-owned, so the D3
 * domain path is removed). tickSize(15) makes the tick lines span the 15px
 * between the label band and the axis bottom; offset(0) keeps tick positions
 * exactly on the scale so markers, grid lines and ticks align to the decimal.
 */
function renderTimeAxis(
    g: SVGGElement,
    xScale: ScaleLinear<number, number>,
    visibleTicks: number[],
    tickStep: number,
    zoom: number,
): void {
    select(g)
        .call(axisBottom(xScale)
            .tickValues(visibleTicks)
            .tickSize(15)
            .offset(0)
            .tickFormat(value => formatAxisTick(Math.max(0, +value), tickStep, zoom)))
        .call(axisSelection => {
            axisSelection.select('.domain').remove();
            axisSelection.selectAll<SVGTextElement, unknown>('text')
                .attr('y', -8)
                .attr('dy', null)
                .attr('class', 'fill-muted-foreground font-mono text-[10px]');
            axisSelection.selectAll<SVGLineElement, unknown>('line')
                .attr('class', 'stroke-border');
        });
}

/** Joins the dashed grid lines (one per row per visible tick) into the D3-owned grid group. */
function renderGridLines(
    g: SVGGElement,
    xScale: ScaleLinear<number, number>,
    rows: TimelineRow[],
    visibleTicks: number[],
): void {
    select(g)
        .selectAll<SVGLineElement, [number, number]>('line')
        .data(rows.flatMap((_, index) => visibleTicks.map(tick => [tick, index] as [number, number])),
            // Keyed by tick time + row so a shifting tick set reuses the matching
            // lines (object constancy) instead of reassigning them by index.
            tickAndRow => `${tickAndRow[0]}:${tickAndRow[1]}`)
        .join('line')
        .attr('x1', tickAndRow => xScale(tickAndRow[0]))
        .attr('x2', tickAndRow => xScale(tickAndRow[0]))
        .attr('y1', tickAndRow => tickAndRow[1] * ROW_HEIGHT)
        .attr('y2', tickAndRow => (tickAndRow[1] + 1) * ROW_HEIGHT)
        .attr('class', 'stroke-border/60')
        .attr('stroke-dasharray', '2 4');
}

export function MethodTimeline({entries}: MethodTimelineProps) {
    // Chronological row order by queue/start timestamp; attempts without usable timestamps keep log order at the end.
    const rows = useMemo<TimelineRow[]>(() => {
        return entries
            .map((entry, ordinal) => ({entry, ordinal, key: attemptKey(entry, ordinal)}))
            .sort((a, b) => {
                const keyA = chronologicalKey(a.entry);
                const keyB = chronologicalKey(b.entry);
                if (keyA !== keyB) return keyA - keyB;
                return a.ordinal - b.ordinal;
            });
    }, [entries]);

    const allTimes = useMemo(() => rows.flatMap(row => eventTimes(row.entry)), [rows]);
    const maxEventTime = allTimes.length > 0 ? Math.max(...allTimes) : 0;
    // The time axis always starts at zero. A small right-side margin keeps the last marker visible.
    const timeEnd = Math.max(maxEventTime * 1.02, 0.001);

    const plotSvgRef = useRef<SVGSVGElement>(null);
    const hasPlot = rows.length > 0 && allTimes.length > 0;
    // D3-owned SVG groups: React renders them empty and never reconciles their
    // children; the effects below hand each group to D3 exclusively.
    const axisRef = useRef<SVGGElement>(null);
    const gridRef = useRef<SVGGElement>(null);
    const {
        zoom,
        plotWidth,
        xScale,
        scrollLeft,
        scrollTop,
        viewportWidth,
        scrollRef,
        onViewportScroll,
        setZoomAround,
        resetZoom,
        focusSpan,
    } = useTimelineViewport({timeEnd, hasPlot, plotSvgRef});

    const visibleStartPx = Math.max(PLOT_PADDING_LEFT, Math.min(plotWidth, scrollLeft));
    const visibleEndPx = Math.max(visibleStartPx, Math.min(plotWidth, scrollLeft + viewportWidth));
    const visibleStartTime = Math.max(0, xScale.invert(visibleStartPx));
    const visibleEndTime = Math.min(timeEnd, xScale.invert(visibleEndPx));
    const tickCount = Math.max(2, Math.round((visibleEndPx - visibleStartPx) / 100));
    // D3 tick generation over the visible window.
    const visibleTicks = useMemo(
        () => (visibleEndTime > visibleStartTime ? ticks(visibleStartTime, visibleEndTime, tickCount) : []),
        [tickCount, visibleEndTime, visibleStartTime],
    );
    const tickStep = visibleTicks.length > 1
        ? Math.abs(visibleTicks[1] - visibleTicks[0])
        : Math.max(visibleEndTime - visibleStartTime, 0);
    const chartHeight = rows.length * ROW_HEIGHT;

    // D3 axis: tick lines and labels are rendered by axisBottom into the isolated
    // axis group, from the D3-generated visible ticks with the preserved formatter.
    useLayoutEffect(() => {
        const g = axisRef.current;
        if (!g) return;
        renderTimeAxis(g, xScale, visibleTicks, tickStep, zoom);
    }, [tickStep, visibleTicks, xScale, zoom]);

    // D3 data join for the dashed per-row grid lines.
    useLayoutEffect(() => {
        const g = gridRef.current;
        if (!g) return;
        renderGridLines(g, xScale, rows, visibleTicks);
    }, [rows, visibleTicks, xScale]);

    // Only the event markers are interactive: clicking one (or Enter/Space on a
    // focused one) centers it and marks it active. Lines (interval bars and
    // ticks) are hover-tooltip-only, and a click anywhere else in the plot
    // clears the active marker. The state survives zooming and scrolling.
    const [activeMarker, setActiveMarker] = useState<ActiveMarker | null>(null);

    // The card element bounds every tooltip in this component: near a plot edge
    // the tooltip shifts/flips to stay inside the card instead of spilling past
    // its borders (the portal would otherwise only avoid the viewport).
    const [timelineCard, setTimelineCard] = useState<HTMLElement | null>(null);
    const tooltipClamp: TooltipClampProps = {collisionBoundary: timelineCard ?? undefined, collisionPadding: 8};

    /** Marker activation: marks it active and centers its timestamp in the focused window. */
    function activateMarker(attemptKey: string, event: TimelineEventId, time: number) {
        setActiveMarker({attemptKey, event});
        focusSpan(timeEnd * FOCUS_WINDOW_FRACTION, time);
    }

    function handleMarkerKeyDown(attemptKey: string, event: TimelineEventId, time: number) {
        return (domEvent: ReactKeyboardEvent<SVGElement>) => {
            if (domEvent.key !== 'Enter' && domEvent.key !== ' ') return;
            domEvent.preventDefault();
            activateMarker(attemptKey, event, time);
        };
    }

    if (!hasPlot) {
        const message = rows.length === 0
            ? 'No compilation attempts were recorded for this method.'
            : 'No non-negative compilation timestamps are available.';
        return (
            <section aria-label="Method compilation timeline" className="rounded-lg bg-card p-4">
                <h2 className="font-semibold">Method compilation timeline</h2>
                <p className="mt-2 text-sm text-muted-foreground">{message}</p>
            </section>
        );
    }

    return (
        <section ref={setTimelineCard}
                 aria-label="Method compilation timeline"
                 className="rounded-[14px] border border-border bg-card p-5 text-card-foreground">
            <div className="mb-3 flex flex-wrap items-start justify-between gap-3">
                <div>
                    <h2 className="font-semibold">Method compilation timeline</h2>
                    <p className="mt-1 text-xs text-muted-foreground">
                        One row per compilation attempt (<code>compile_id</code>), ordered by queue time. Time starts
                        at 0 seconds.
                    </p>
                </div>
                <div className="flex items-center gap-1">
                    <button
                        type="button"
                        onClick={() => setZoomAround(1.5)}
                        className="inline-flex size-8 items-center justify-center rounded-md border border-border text-muted-foreground hover:bg-muted"
                        aria-label="Zoom in"
                        title="Zoom in"
                    >
                        <ZoomIn className="size-4"/>
                    </button>
                    <button
                        type="button"
                        onClick={() => setZoomAround(1 / 1.5)}
                        className="inline-flex size-8 items-center justify-center rounded-md border border-border text-muted-foreground hover:bg-muted"
                        aria-label="Zoom out"
                        title="Zoom out"
                        disabled={zoom <= MIN_ZOOM}
                    >
                        <ZoomOut className="size-4"/>
                    </button>
                    <span
                        className="inline-flex h-8 min-w-14 items-center justify-center rounded-md border border-border px-2 font-mono text-xs text-muted-foreground"
                        title="Zoom level"
                    >
                        {zoomPercentFormatter.format(zoom * 100)}%
                    </span>
                    <button
                        type="button"
                        onClick={resetZoom}
                        className="inline-flex h-8 items-center gap-1.5 rounded-md border border-border px-2 text-xs text-muted-foreground hover:bg-muted"
                        title="Reset time scale"
                    >
                        <RotateCcw className="size-3.5"/>
                        Reset
                    </button>
                </div>
            </div>

            <TimelineLegend/>

            {/* The label region sits left of the scroll area, so the timeline starts
                at its right border and never slides underneath it; the label column
                follows the plot's vertical scroll to keep the rows aligned. */}
            <div className="flex rounded-md border border-border/70"
                 onClick={() => setActiveMarker(null)}>
                {/* max-h-136 caps this column at the same height as the timeline viewport below. */}
                <div className="flex max-h-136 shrink-0 flex-col bg-card" style={{width: LABEL_WIDTH}}>
                    <div
                        className="flex h-10.5 shrink-0 items-center border-b border-r border-border bg-muted px-3 text-xs font-medium text-muted-foreground">
                        Compile attempt
                    </div>
                    <div className="min-h-0 flex-1 overflow-hidden">
                        <div style={{transform: `translateY(${-scrollTop}px)`}}>
                            {rows.map(row => (
                                <AttemptTimelineLabel key={row.key} row={row}/>
                            ))}
                        </div>
                    </div>
                </div>

                <ScrollAreaPrimitive.Root
                    data-slot="scroll-area"
                    className="relative min-w-0 flex-1 **:data-[slot=scroll-area-viewport]:max-h-136"
                >
                    <ScrollAreaPrimitive.Viewport
                        ref={scrollRef}
                        onScroll={onViewportScroll}
                        data-slot="scroll-area-viewport"
                        className="size-full rounded-[inherit] transition-[color,box-shadow] outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-1"
                    >
                        <div style={{width: plotWidth}}>
                            <div className="sticky top-0 z-30 h-10.5 border-b border-border bg-card">
                                <svg width={plotWidth} height={AXIS_HEIGHT} role="img"
                                     aria-label="Elapsed log time axis">
                                    {/* D3 axisBottom renders the tick lines and labels into this group;
                                        the effect positions it 27px down so tick lines span 27..42. */}
                                    <g ref={axisRef} transform="translate(0, 27)"/>
                                    <line x1="0" x2={plotWidth} y1={AXIS_HEIGHT - 1} y2={AXIS_HEIGHT - 1}
                                          className="stroke-border"/>
                                </svg>
                            </div>

                            <div className="relative">
                                <svg
                                    ref={plotSvgRef}
                                    width={plotWidth}
                                    height={chartHeight}
                                    role="group"
                                    aria-label="Compilation events by attempt"
                                    className="cursor-default"
                                >
                                    {/* D3 joins the dashed grid lines for every row and visible
                                        tick into this group; row structure below stays React. */}
                                    <g ref={gridRef}/>

                                    {rows.map((row, index) => {
                                        const entry = row.entry;
                                        const rowTop = index * ROW_HEIGHT;
                                        const centerY = rowTop + ROW_HEIGHT / 2;
                                        const queued = validSeconds(entry.queuedSeconds);
                                        const start = validSeconds(entry.compileStartSeconds);
                                        const emit = validSeconds(entry.methodEmitSeconds);
                                        const display = attemptDisplay(entry, row.ordinal);
                                        const isMarkerActive = (event: TimelineEventId) =>
                                            activeMarker !== null
                                            && activeMarker.attemptKey === row.key
                                            && activeMarker.event === event;

                                        return (
                                            <g key={row.key}>
                                                <line x1="0" x2={plotWidth} y1={rowTop + ROW_HEIGHT}
                                                      y2={rowTop + ROW_HEIGHT} className="stroke-border/70"/>
                                                {(['queue-wait', 'execution'] as const).map(phase => {
                                                    const interval = phaseInterval(entry, phase);
                                                    return interval === null ? null : (
                                                        <IntervalPhase
                                                            key={phase}
                                                            entry={entry}
                                                            phase={phase}
                                                            interval={interval}
                                                            centerY={centerY}
                                                            x={xScale}
                                                            clamp={tooltipClamp}
                                                        />
                                                    );
                                                })}

                                                {queued !== null && isMarkerActive('queued') && (
                                                    <circle
                                                        data-active-dot="queued"
                                                        cx={xScale(queued)}
                                                        cy={centerY}
                                                        r="8"
                                                        fill="none"
                                                        strokeWidth={1.5}
                                                        pointerEvents="none"
                                                        className="stroke-ring"
                                                    />
                                                )}
                                                {queued !== null && (
                                                    <Tooltip>
                                                        <TooltipTrigger
                                                            render={<circle
                                                                data-event="queued"
                                                                cx={xScale(queued)}
                                                                cy={centerY}
                                                                r="5"
                                                                tabIndex={0}
                                                                role="button"
                                                                aria-pressed={isMarkerActive('queued')}
                                                                aria-label={`Queued, ${display} at ${formatLogSeconds(queued)}`}
                                                                onClick={domEvent => {
                                                                    domEvent.stopPropagation();
                                                                    activateMarker(row.key, 'queued', queued);
                                                                }}
                                                                onKeyDown={handleMarkerKeyDown(row.key, 'queued', queued)}
                                                                className="fill-warning stroke-card cursor-pointer"
                                                                strokeWidth="2"
                                                            />}/>
                                                        <TimelineTooltipContent {...tooltipClamp}
                                                                                className="flex-col items-start gap-1">
                                                            <TooltipBody title="Queued"
                                                                         rows={eventTooltipRows(entry, display, queued,
                                                                             entry.iicount === null ? null : {
                                                                                 label: 'iicount',
                                                                                 value: formatCount(entry.iicount),
                                                                             })}/>
                                                        </TimelineTooltipContent>
                                                    </Tooltip>
                                                )}
                                                {start !== null && isMarkerActive('task-start') && (
                                                    <rect
                                                        data-active-dot="task-start"
                                                        x={xScale(start) - 8}
                                                        y={centerY - 8}
                                                        width="16"
                                                        height="16"
                                                        rx="2"
                                                        transform={`rotate(45 ${xScale(start)} ${centerY})`}
                                                        fill="none"
                                                        strokeWidth={1.5}
                                                        pointerEvents="none"
                                                        className="stroke-ring"
                                                    />
                                                )}
                                                {start !== null && (
                                                    <Tooltip>
                                                        <TooltipTrigger
                                                            render={<rect
                                                                data-event="task-start"
                                                                x={xScale(start) - 5}
                                                                y={centerY - 5}
                                                                width="10"
                                                                height="10"
                                                                rx="1.5"
                                                                transform={`rotate(45 ${xScale(start)} ${centerY})`}
                                                                tabIndex={0}
                                                                role="button"
                                                                aria-pressed={isMarkerActive('task-start')}
                                                                aria-label={`Task started, ${display} at ${formatLogSeconds(start)}`}
                                                                onClick={domEvent => {
                                                                    domEvent.stopPropagation();
                                                                    activateMarker(row.key, 'task-start', start);
                                                                }}
                                                                onKeyDown={handleMarkerKeyDown(row.key, 'task-start', start)}
                                                                className="fill-chart-1 stroke-card cursor-pointer"
                                                                strokeWidth="1.5"
                                                            />}/>
                                                        <TimelineTooltipContent {...tooltipClamp}
                                                                                className="flex-col items-start gap-1">
                                                            <TooltipBody title="Task started"
                                                                         rows={eventTooltipRows(entry, display, start,
                                                                             entry.iicount === null ? null : {
                                                                                 label: 'iicount',
                                                                                 value: formatCount(entry.iicount),
                                                                             })}/>
                                                        </TimelineTooltipContent>
                                                    </Tooltip>
                                                )}
                                                {emit !== null && isMarkerActive('emit') && (
                                                    <circle
                                                        data-active-dot="emit"
                                                        cx={xScale(emit)}
                                                        cy={centerY}
                                                        r="8"
                                                        fill="none"
                                                        strokeWidth={1.5}
                                                        pointerEvents="none"
                                                        className="stroke-ring"
                                                    />
                                                )}
                                                {emit !== null && (
                                                    <Tooltip>
                                                        <TooltipTrigger
                                                            render={<circle
                                                                data-event="emit"
                                                                cx={xScale(emit)}
                                                                cy={centerY}
                                                                r="5"
                                                                tabIndex={0}
                                                                role="button"
                                                                aria-pressed={isMarkerActive('emit')}
                                                                aria-label={`nmethod installed, ${display} at ${formatLogSeconds(emit)}`}
                                                                onClick={domEvent => {
                                                                    domEvent.stopPropagation();
                                                                    activateMarker(row.key, 'emit', emit);
                                                                }}
                                                                onKeyDown={handleMarkerKeyDown(row.key, 'emit', emit)}
                                                                className="fill-success stroke-card cursor-pointer"
                                                                strokeWidth="2"
                                                            />}/>
                                                        <TimelineTooltipContent {...tooltipClamp}
                                                                                className="flex-col items-start gap-1">
                                                            <TooltipBody title="nmethod installed"
                                                                         rows={eventTooltipRows(entry, display, emit,
                                                                             entry.nativeSize === null ? null : {
                                                                                 label: 'Native size',
                                                                                 value: formatBytes(entry.nativeSize),
                                                                             })}/>
                                                        </TimelineTooltipContent>
                                                    </Tooltip>
                                                )}
                                            </g>
                                        );
                                    })}

                                </svg>
                            </div>
                        </div>
                    </ScrollAreaPrimitive.Viewport>
                    <ScrollBar/>
                    <ScrollBar orientation="horizontal"/>
                    <ScrollAreaPrimitive.Corner/>
                </ScrollAreaPrimitive.Root>
            </div>

            <div className="mt-3 flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                <span>Elapsed time since start of log</span>
                <span>Ctrl/⌘ + wheel to zoom · Hover a marker or phase for details · Click a marker to center
                    it · Click anywhere else to clear the active marker</span>
            </div>
        </section>
    );
}

type IntervalPhaseProps = {
    entry: CompilationTimelineEntry;
    phase: PhaseId;
    interval: TimelineInterval;
    centerY: number;
    x: ScaleLinear<number, number>;
    /** Collision props that keep the tooltip inside the timeline card. */
    clamp: TooltipClampProps;
};

/**
 * One interval phase (queue wait or execution) of one attempt row: the visible
 * geometry (true-width bar, or a compact tick when subpixel) plus an invisible
 * hover target for the tooltip. Lines are deliberately NOT interactive — no
 * click, no keyboard, no selection; only the event markers are.
 */
function IntervalPhase({entry, phase, interval, centerY, x, clamp}: IntervalPhaseProps) {
    const startX = x(interval.start);
    const endX = x(interval.end);
    // >= 0: phaseInterval guarantees interval.end >= interval.start and x is monotonic.
    const trueWidth = endX - startX;
    const centerX = (startX + endX) / 2;
    const compact = trueWidth < MIN_READABLE_BAR_PX;
    const barClass = phase === 'queue-wait' ? 'fill-warning/45' : 'fill-chart-1/45';
    const compactClass = phase === 'queue-wait' ? 'fill-warning' : 'fill-chart-1';
    const hitWidth = Math.max(trueWidth, INTERVAL_HIT_MIN_WIDTH_PX);

    return (
        <>
            {compact ? (
                <rect
                    data-phase={phase}
                    data-short-interval="true"
                    x={centerX - SHORT_TICK_WIDTH_PX / 2}
                    y={centerY - SHORT_TICK_HEIGHT_PX / 2}
                    width={SHORT_TICK_WIDTH_PX}
                    height={SHORT_TICK_HEIGHT_PX}
                    rx={1}
                    className={compactClass}
                />
            ) : (
                <rect
                    data-phase={phase}
                    x={startX}
                    y={centerY - 3}
                    width={trueWidth}
                    height="6"
                    rx="3"
                    className={barClass}
                />
            )}
            <Tooltip>
                <TooltipTrigger
                    render={<rect
                        data-interval-hit={phase}
                        x={centerX - hitWidth / 2}
                        y={centerY - INTERVAL_HIT_HEIGHT_PX / 2}
                        width={hitWidth}
                        height={INTERVAL_HIT_HEIGHT_PX}
                        className="fill-transparent"
                    />}/>
                <TimelineTooltipContent {...clamp} className="flex-col items-start gap-1">
                    <TooltipBody title={PHASE_TITLES[phase]}
                                 rows={intervalTooltipRows(entry, interval.start, interval.end)}/>
                </TimelineTooltipContent>
            </Tooltip>
        </>
    );
}

function TimelineLegend() {
    const items = [
        {label: 'Queued', className: 'size-2.5 rounded-full bg-warning'},
        {label: 'Task start', className: 'size-2.5 rotate-45 rounded-[1px] bg-chart-1'},
        {label: 'nmethod installed', className: 'size-2.5 rounded-full bg-success'},
    ];

    return (
        <div
            aria-label="Timeline legend"
            className="mb-3 flex flex-wrap items-center gap-x-5 gap-y-2 rounded-[10px] border border-border bg-muted/25 px-3.5 py-2.5 text-xs text-muted-foreground"
        >
            {items.map(item => (
                <span key={item.label} className="inline-flex items-center gap-2">
                    <i aria-hidden="true" className={item.className}/>
                    {item.label}
                </span>
            ))}
            <span aria-hidden="true" className="w-px self-stretch bg-border"/>
            <span className="inline-flex items-center gap-2">
                <i aria-hidden="true" className="h-1 w-4.5 rounded-sm bg-warning/45"/>
                Queue wait
            </span>
            <span className="inline-flex items-center gap-2">
                <i aria-hidden="true" className="h-1 w-4.5 rounded-sm bg-chart-1/45"/>
                Compilation execution
            </span>
        </div>
    );
}

function AttemptTimelineLabel({row}: { row: TimelineRow }) {
    const entry = row.entry;
    const compiler = entry.compiler ? classificationBadge(entry.compiler, null) : null;
    const level = entry.level ? levelBadge(entry.level) : null;
    const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
    const currentOutcome = outcome(entry);
    // A STALE_TASK compiler already renders the "Stale" badge; only show the flag badge otherwise.
    const showStaleBadge = entry.stale && entry.compiler !== 'STALE_TASK';

    return (
        <div
            data-attempt={row.key}
            className="flex h-11 w-full flex-col justify-center overflow-hidden border-b border-r border-border px-3"
        >
            <span className="flex flex-wrap items-center gap-1.5">
                <span className="font-mono text-xs font-medium">{attemptDisplay(entry, row.ordinal)}</span>
                {compiler && <Badge variant="ghost" className={compiler.className}>{compiler.label}</Badge>}
                {level && <Badge variant="ghost" className={level.className}>{level.label}</Badge>}
                {showStaleBadge && <Badge variant="ghost" className="bg-warning/10 text-warning">Stale</Badge>}
            </span>
            <span className="flex items-center gap-1.5 text-xs text-muted-foreground">
                <span>{kind?.label ?? 'Unknown kind'}</span>
                <span className={cn('inline-flex items-center gap-1.5', currentOutcome === 'Failed'
                    ? 'text-destructive'
                    : currentOutcome === 'Installed' ? 'text-success' : '')}>
                    {currentOutcome !== 'Unknown' && (
                        <i
                            aria-hidden="true"
                            className={cn('size-1.5 rounded-full',
                                currentOutcome === 'Failed' ? 'bg-destructive' : 'bg-success')}
                        />
                    )}
                    {currentOutcome}
                </span>
            </span>
        </div>
    );
}
