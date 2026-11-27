import {useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';
import {RotateCcw, ZoomIn, ZoomOut} from 'lucide-react';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {outcome} from './compilationOutcome.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {formatLogSeconds} from '@/lib/format.ts';
import {ScrollArea as ScrollAreaPrimitive} from '@base-ui/react/scroll-area';
import {Badge} from '@/components/ui/badge.tsx';
import {ScrollBar} from '@/components/ui/scroll-area.tsx';

type MethodTimelineProps = {
    entries: CompilationTimelineEntry[];
};

type ZoomAnchor = {
    time: number;
    viewportX: number;
};

const BASE_PLOT_WIDTH = 1100;
const PLOT_PADDING_LEFT = 20;
const LABEL_WIDTH = 208;
const ROW_HEIGHT = 56;
const AXIS_HEIGHT = 42;
const MIN_ZOOM = 1;
const MAX_ZOOM = 1000;

function eventTimes(entry: CompilationTimelineEntry): number[] {
    return [entry.queuedSeconds, entry.compileStartSeconds, entry.methodEmitSeconds]
        .filter((time): time is number => time !== null && Number.isFinite(time) && time >= 0);
}

const axisNumberFormatter = new Intl.NumberFormat('en-US', {
    maximumSignificantDigits: 4,
});

function formatAxisTick(value: number, tickStep: number, zoom: number): string {
    // Keep one unit across the entire axis. Start in seconds on the initial view
    // and only switch down to milliseconds when zoomed in (or at sub-ms steps).
    if (tickStep < 1 && (zoom > MIN_ZOOM || tickStep < 0.001)) {
        return `${axisNumberFormatter.format(value * 1000)} ms`;
    }
    if (tickStep >= 60) {
        return `${axisNumberFormatter.format(value / 60)} min`;
    }
    return formatLogSeconds(value);
}

function niceTicks(start: number, stop: number, count: number): number[] {
    if (!(stop > start) || count < 1) return [start];
    const rawStep = (stop - start) / count;
    const power = Math.floor(Math.log10(rawStep));
    const fraction = rawStep / 10 ** power;
    const niceFraction = fraction <= 1.5 ? 1 : fraction <= 3 ? 2 : fraction <= 7 ? 5 : 10;
    const step = niceFraction * 10 ** power;
    if (!Number.isFinite(step) || step <= 0) return [start];

    const first = Math.ceil(start / step);
    const last = Math.floor(stop / step);
    const result: number[] = [];
    for (let i = first; i <= last; i += 1) {
        result.push(Number((i * step).toPrecision(12)));
    }
    return result.length > 0 ? result : [start];
}

function attemptKey(entry: CompilationTimelineEntry, index: number): string {
    return entry.compileId === null ? `attempt-${index}` : entry.compileId;
}

function readVisiblePlotWidth(viewport: HTMLDivElement | null): number {
    if (!viewport) return BASE_PLOT_WIDTH;
    const plotArea = viewport.clientWidth - LABEL_WIDTH;
    return plotArea > 0 ? plotArea : BASE_PLOT_WIDTH;
}

export function MethodTimeline({entries}: MethodTimelineProps) {
    const allTimes = useMemo(() => entries.flatMap(eventTimes), [entries]);
    const maxEventTime = allTimes.length > 0 ? Math.max(...allTimes) : 0;
    // The time axis always starts at zero. A small right-side margin keeps the last marker visible.
    const timeEnd = Math.max(maxEventTime * 1.02, 0.001);

    const [zoom, setZoom] = useState(MIN_ZOOM);
    const [scrollLeft, setScrollLeft] = useState(0);
    const [viewportWidth, setViewportWidth] = useState(BASE_PLOT_WIDTH);
    const [selectedAttempt, setSelectedAttempt] = useState<string | null>(null);
    const scrollRef = useRef<HTMLDivElement>(null);
    const plotSvgRef = useRef<SVGSVGElement>(null);
    const zoomAnchorRef = useRef<ZoomAnchor | null>(null);

    const plotWidth = BASE_PLOT_WIDTH * zoom;
    const usablePlotWidth = plotWidth - PLOT_PADDING_LEFT;
    const x = useCallback(
        (time: number) => PLOT_PADDING_LEFT + (time / timeEnd) * usablePlotWidth,
        [timeEnd, usablePlotWidth],
    );
    const invertX = useCallback(
        (px: number) => ((px - PLOT_PADDING_LEFT) / usablePlotWidth) * timeEnd,
        [timeEnd, usablePlotWidth],
    );
    const visibleStartPx = Math.max(PLOT_PADDING_LEFT, Math.min(plotWidth, scrollLeft));
    const visibleEndPx = Math.max(visibleStartPx, Math.min(plotWidth, scrollLeft + viewportWidth));
    const visibleStartTime = Math.max(0, invertX(visibleStartPx));
    const visibleEndTime = Math.min(timeEnd, invertX(visibleEndPx));
    const tickCount = Math.max(2, Math.round((visibleEndPx - visibleStartPx) / 100));
    const ticks = useMemo(
        () => niceTicks(visibleStartTime, visibleEndTime, tickCount),
        [tickCount, visibleEndTime, visibleStartTime],
    );
    const tickStep = ticks.length > 1 ? Math.abs(ticks[1] - ticks[0]) : Math.max(visibleEndTime - visibleStartTime, 0);
    const chartHeight = entries.length * ROW_HEIGHT;

    useLayoutEffect(() => {
        const viewport = scrollRef.current;
        if (!viewport) return;

        const anchor = zoomAnchorRef.current;
        if (anchor) {
            viewport.scrollLeft = Math.max(0, x(anchor.time) - anchor.viewportX);
            zoomAnchorRef.current = null;
        }

        const nextScrollLeft = viewport.scrollLeft;
        const nextViewportWidth = readVisiblePlotWidth(viewport);
        setScrollLeft(prev => (prev === nextScrollLeft ? prev : nextScrollLeft));
        setViewportWidth(prev => (prev === nextViewportWidth ? prev : nextViewportWidth));
    }, [plotWidth, timeEnd, x]);

    function handleScroll() {
        const viewport = scrollRef.current;
        if (!viewport) return;
        setScrollLeft(viewport.scrollLeft);
        setViewportWidth(readVisiblePlotWidth(viewport));
    }

    const setZoomAround = useCallback((factor: number, clientX?: number) => {
        const viewport = scrollRef.current;
        if (!viewport) {
            setZoom(current => Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, current * factor)));
            return;
        }

        const bounds = viewport.getBoundingClientRect();
        const viewportX = clientX === undefined
            ? Math.max(0, (viewport.clientWidth - LABEL_WIDTH) / 2)
            : Math.max(0, Math.min(viewport.clientWidth - LABEL_WIDTH, clientX - bounds.left - LABEL_WIDTH));
        const contentX = viewport.scrollLeft + viewportX;
        const time = Math.max(0, invertX(contentX));

        zoomAnchorRef.current = {time, viewportX};
        setZoom(current => Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, current * factor)));
    }, [invertX]);

    function resetZoom() {
        zoomAnchorRef.current = {time: 0, viewportX: PLOT_PADDING_LEFT};
        setZoom(MIN_ZOOM);
        if (scrollRef.current) scrollRef.current.scrollLeft = 0;
    }

    const hasPlot = entries.length > 0 && allTimes.length > 0;
    useEffect(() => {
        const svg = plotSvgRef.current;
        if (!hasPlot || !svg) return;

        function onWheel(event: WheelEvent) {
            if (!event.ctrlKey && !event.metaKey) return;
            event.preventDefault();
            setZoomAround(event.deltaY > 0 ? 0.8 : 1.25, event.clientX);
        }

        svg.addEventListener('wheel', onWheel, {passive: false});
        return () => svg.removeEventListener('wheel', onWheel);
    }, [hasPlot, setZoomAround]);

    if (entries.length === 0) {
        return (
            <section aria-label="Method compilation timeline" className="rounded-lg bg-card p-4">
                <h2 className="font-semibold">Method compilation timeline</h2>
                <p className="mt-2 text-sm text-muted-foreground">No compilation attempts were recorded for this
                    method.</p>
            </section>
        );
    }

    if (allTimes.length === 0) {
        return (
            <section aria-label="Method compilation timeline" className="rounded-lg bg-card p-4">
                <h2 className="font-semibold">Method compilation timeline</h2>
                <p className="mt-2 text-sm text-muted-foreground">No non-negative compilation timestamps are
                    available.</p>
            </section>
        );
    }

    return (
        <section aria-label="Method compilation timeline"
                 className="rounded-[14px] border border-border bg-card p-5 text-card-foreground">
            <div className="mb-3 flex flex-wrap items-start justify-between gap-3">
                <div>
                    <h2 className="font-semibold">Method compilation timeline</h2>
                    <p className="mt-1 text-xs text-muted-foreground">
                        One row per compilation attempt (<code>compile_id</code>). Time starts at 0 seconds.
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

            <ScrollAreaPrimitive.Root
                data-slot="scroll-area"
                className="relative rounded-md border border-border/70 **:data-[slot=scroll-area-viewport]:max-h-136"
            >
                <ScrollAreaPrimitive.Viewport
                    ref={scrollRef}
                    onScroll={handleScroll}
                    data-slot="scroll-area-viewport"
                    className="size-full rounded-[inherit] transition-[color,box-shadow] outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-1"
                >
                    <div className="grid"
                         style={{
                             gridTemplateColumns: `${LABEL_WIDTH}px ${plotWidth}px`,
                             width: LABEL_WIDTH + plotWidth
                         }}>
                        <div
                            className="sticky top-0 left-0 z-40 flex h-10.5 items-center border-b border-r border-border bg-muted/95 px-3 text-xs font-medium text-muted-foreground backdrop-blur">
                            Compile attempt
                        </div>
                        <div className="sticky top-0 z-30 h-10.5 border-b border-border bg-card">
                            <svg width={plotWidth} height={AXIS_HEIGHT} role="img" aria-label="Elapsed log time axis">
                                {ticks.map(tick => (
                                    <g key={tick}>
                                        <line x1={x(tick)} x2={x(tick)} y1="27" y2={AXIS_HEIGHT}
                                              className="stroke-border"/>
                                        <text x={x(tick)} y="19" textAnchor="middle"
                                              className="fill-muted-foreground font-mono text-[10px]">
                                            {formatAxisTick(Math.max(0, tick), tickStep, zoom)}
                                        </text>
                                    </g>
                                ))}
                                <line x1="0" x2={plotWidth} y1={AXIS_HEIGHT - 1} y2={AXIS_HEIGHT - 1}
                                      className="stroke-border"/>
                            </svg>
                        </div>

                        <div className="sticky left-0 z-20 bg-card">
                            {entries.map((entry, index) => (
                                <AttemptTimelineLabel
                                    key={attemptKey(entry, index)}
                                    entry={entry}
                                    index={index}
                                    selected={selectedAttempt === attemptKey(entry, index)}
                                    onClick={() => setSelectedAttempt(attemptKey(entry, index))}
                                />
                            ))}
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
                                {entries.map((entry, index) => {
                                    const rowTop = index * ROW_HEIGHT;
                                    const centerY = rowTop + ROW_HEIGHT / 2;
                                    const key = attemptKey(entry, index);
                                    const failed = entry.failed && entry.methodEmitSeconds === null;

                                    return (
                                        <g
                                            key={key}
                                            onClick={() => setSelectedAttempt(key)}
                                            className="cursor-pointer"
                                        >
                                            {selectedAttempt === key && (
                                                <rect x="0" y={rowTop} width={plotWidth} height={ROW_HEIGHT}
                                                      className="fill-primary/5"/>
                                            )}
                                            {ticks.map(tick => (
                                                <line key={tick} x1={x(tick)} x2={x(tick)} y1={rowTop}
                                                      y2={rowTop + ROW_HEIGHT} className="stroke-border/60"
                                                      strokeDasharray="2 4"/>
                                            ))}
                                            <line x1="0" x2={plotWidth} y1={rowTop + ROW_HEIGHT}
                                                  y2={rowTop + ROW_HEIGHT} className="stroke-border/70"/>

                                            {entry.queuedSeconds !== null && entry.compileStartSeconds !== null &&
                                                entry.queuedSeconds >= 0 && entry.compileStartSeconds >= entry.queuedSeconds && (
                                                    <rect
                                                        x={x(entry.queuedSeconds)}
                                                        y={centerY - 2}
                                                        width={Math.max(1, x(entry.compileStartSeconds) - x(entry.queuedSeconds))}
                                                        height="4"
                                                        rx="2"
                                                        fill={entry.failed ? 'rgba(240, 85, 61, 0.42)' : 'rgba(227, 179, 65, 0.40)'}
                                                    />
                                                )}
                                            {entry.compileStartSeconds !== null && entry.methodEmitSeconds !== null &&
                                                entry.compileStartSeconds >= 0 && entry.methodEmitSeconds >= entry.compileStartSeconds && (
                                                    <rect
                                                        x={x(entry.compileStartSeconds)}
                                                        y={centerY - 2}
                                                        width={Math.max(1, x(entry.methodEmitSeconds) - x(entry.compileStartSeconds))}
                                                        height="4"
                                                        rx="2"
                                                        fill={failed ? 'rgba(240, 85, 61, 0.42)' : 'rgba(76, 141, 255, 0.42)'}
                                                    />
                                                )}
                                            {entry.queuedSeconds !== null && entry.queuedSeconds >= 0 && (
                                                <circle cx={x(entry.queuedSeconds)} cy={centerY} r="4.5"
                                                        className="fill-[#e3b341] stroke-card" strokeWidth="2">
                                                    <title>{`Queued at ${formatLogSeconds(entry.queuedSeconds)}`}</title>
                                                </circle>
                                            )}
                                            {entry.compileStartSeconds !== null && entry.compileStartSeconds >= 0 && (
                                                <rect
                                                    x={x(entry.compileStartSeconds) - 4.5}
                                                    y={centerY - 4.5}
                                                    width="9"
                                                    height="9"
                                                    rx="1"
                                                    transform={`rotate(45 ${x(entry.compileStartSeconds)} ${centerY})`}
                                                    className={failed
                                                        ? 'fill-[#f0553d] stroke-card'
                                                        : 'fill-[#4c8dff] stroke-card'}
                                                    strokeWidth="1.5"
                                                >
                                                    <title>{failed
                                                        ? `Compilation failed; task start at ${formatLogSeconds(entry.compileStartSeconds)}`
                                                        : `Task started at ${formatLogSeconds(entry.compileStartSeconds)}`}</title>
                                                </rect>
                                            )}
                                            {entry.methodEmitSeconds !== null && entry.methodEmitSeconds >= 0 && (
                                                <circle cx={x(entry.methodEmitSeconds)} cy={centerY} r="4.5"
                                                        className="fill-[#3fb950] stroke-card" strokeWidth="2">
                                                    <title>{`nmethod installed at ${formatLogSeconds(entry.methodEmitSeconds)}`}</title>
                                                </circle>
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

            <div className="mt-3 flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                <span>Elapsed time since start of log</span>
                <span>Ctrl/⌘ + wheel to zoom · Use the horizontal scrollbar to inspect the full timeline</span>
            </div>
        </section>
    );
}

function TimelineLegend() {
    const items = [
        {label: 'Queued', className: 'size-2.5 rounded-full bg-[#e3b341]'},
        {label: 'Task start', className: 'size-2.5 rotate-45 rounded-[1px] bg-[#4c8dff]'},
        {label: 'nmethod installed', className: 'size-2.5 rounded-full bg-[#3fb950]'},
        {label: 'Failed', className: 'size-2.5 rounded-full bg-[#f0553d]'},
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
                <i aria-hidden="true" className="h-1 w-4.5 rounded-sm bg-[#e3b341]/45"/>
                Queue wait
            </span>
            <span className="inline-flex items-center gap-2">
                <i aria-hidden="true" className="h-1 w-4.5 rounded-sm bg-[#4c8dff]/50"/>
                Compilation execution
            </span>
        </div>
    );
}

function AttemptTimelineLabel({
                                  entry,
                                  index,
                                  selected,
                                  onClick,
                              }: {
    entry: CompilationTimelineEntry;
    index: number;
    selected: boolean;
    onClick: () => void;
}) {
    const compiler = entry.compiler ? classificationBadge(entry.compiler, null) : null;
    const level = entry.level ? levelBadge(entry.level) : null;
    const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
    const currentOutcome = outcome(entry);

    return (
        <button
            type="button"
            onClick={onClick}
            className={`flex h-14 w-full flex-col justify-center overflow-hidden border-b border-r border-border px-3 text-left hover:bg-muted/60 ${selected ? 'bg-primary/5' : 'bg-card'}`}
        >
            <span className="flex flex-wrap items-center gap-1.5">
                <span className="font-mono text-xs font-medium">
                    {entry.compileId === null ? `Attempt ${index + 1}` : `#${entry.compileId}`}
                </span>
                {compiler && <Badge variant="ghost" className={compiler.className}>{compiler.label}</Badge>}
                {level && <Badge variant="ghost" className={level.className}>{level.label}</Badge>}
                {entry.stale && <Badge variant="ghost" className="bg-warning/10 text-warning">Stale</Badge>}
            </span>
            <span className="flex items-center gap-1.5 text-xs text-muted-foreground">
                <span>{kind?.label ?? 'Unknown kind'}</span>
                <span className={`inline-flex items-center gap-1.5 ${currentOutcome === 'Failed'
                    ? 'text-[#f0553d]'
                    : currentOutcome === 'Installed' ? 'text-[#3fb950]' : ''}`}>
                    {currentOutcome !== 'Unknown' && (
                        <i
                            aria-hidden="true"
                            className={`size-1.5 rounded-full ${currentOutcome === 'Failed' ? 'bg-[#f0553d]' : 'bg-[#3fb950]'}`}
                        />
                    )}
                    {currentOutcome}
                </span>
            </span>
        </button>
    );
}
