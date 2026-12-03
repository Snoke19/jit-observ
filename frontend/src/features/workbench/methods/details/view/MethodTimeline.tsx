import type {RefObject, UIEvent} from 'react';
import {useCallback, useLayoutEffect, useMemo, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {format, precisionFixed, scaleLinear} from 'd3';
import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {cn} from 'cn';
import {outcome} from "@/features/workbench/methods/details/compilationOutcome.ts";
import {computeInterval, validSeconds} from './intervalGeometry.ts';

type MethodTimelineProps = {
    entries: CompilationTimelineEntry[];
};

const COLUMNS = 'grid-cols-[40px_75px_52px_1fr]';
const ROW_HEIGHT = 'h-10';
const ROW_HEIGHT_PX = 40; // keep in sync with ROW_HEIGHT
const RULER_HEIGHT = 'h-8';
const RULER_HEIGHT_PX = 32; // keep in sync with RULER_HEIGHT
const BAR_HEIGHT = 'h-1.5';

/**
 * All the tunable "feel" knobs for the timeline's horizontal scale, in one
 * place. Adjust freely — nothing elsewhere in the file hardcodes these.
 */
const TIMELINE_SCALE = {
    /**
     * Zoom is a multiplier on the track's natural (100%) width. Kept >= 1:
     * every other calculation in this file (e.g. TimelineTrack's
     * contentWidth) assumes zoom can only grow the track past the pane's
     * width, never shrink it below. If you ever need to allow zooming out
     * past 100%, re-add an explicit floor at the contentWidth calculation.
     */
    minZoom: 1,
    maxZoom: 8,
    /** Multiplier applied per +/- click. */
    zoomStepFactor: 1.5,
    /** D3 picks a "nice" tick count near this target; it won't be exact. */
    targetPixelsPerTick: 80,
    minTickCount: 2,
    maxTickCount: 200,
};

function attemptKey(entry: CompilationTimelineEntry, index: number): string {
    return entry.compileId === null ? `attempt-${index}` : entry.compileId;
}

type Attempt = {
    key: string;
    entry: CompilationTimelineEntry;
};

function computeDomainMax(entries: CompilationTimelineEntry[]): number {
    let max = 0;
    for (const entry of entries) {
        for (const value of [entry.queuedSeconds, entry.compileStartSeconds, entry.methodEmitSeconds]) {
            const time = validSeconds(value);
            if (time !== null && time > max) max = time;
        }
    }
    return max;
}

function clampZoom(zoom: number): number {
    return Math.min(TIMELINE_SCALE.maxZoom, Math.max(TIMELINE_SCALE.minZoom, zoom));
}

function createTickFormatter(stepSeconds: number): (value: number) => string {
    const safeStep = stepSeconds > 0 ? stepSeconds : 1;
    const inMs = safeStep < 1;
    const scaledStep = inMs ? safeStep * 1000 : safeStep;
    // precisionFixed derives the fixed-decimal digits needed for this step
    // from D3's own exponent math, so a step like 10 arriving as
    // 9.999999999999998 after the ms conversion is handled correctly.
    const decimals = precisionFixed(scaledStep);
    const fmt = format(`,.${decimals}~f`);
    return (value: number) => `${fmt(inMs ? value * 1000 : value)} ${inMs ? 'ms' : 's'}`;
}

function useContainerSize<T extends HTMLElement>(): [RefObject<T | null>, { width: number; height: number }] {
    const ref = useRef<T>(null);
    const [size, setSize] = useState({width: 0, height: 0});

    useLayoutEffect(() => {
        const el = ref.current;
        if (!el) return;

        setSize({width: el.clientWidth, height: el.clientHeight});
        if (typeof ResizeObserver === 'undefined') return;
        const observer = new ResizeObserver(([entry]) => {
            if (entry) {
                setSize({width: entry.contentRect.width, height: entry.contentRect.height});
            }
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
    const handleZoomIn = useCallback(
        () => setZoom(z => clampZoom(z * TIMELINE_SCALE.zoomStepFactor)),
        [],
    );
    const handleZoomOut = useCallback(
        () => setZoom(z => clampZoom(z / TIMELINE_SCALE.zoomStepFactor)),
        [],
    );

    const listRef = useRef<HTMLDivElement>(null);
    const handleTrackScroll = useCallback((event: UIEvent<HTMLDivElement>) => {
        if (listRef.current) {
            listRef.current.style.transform = `translateY(${-event.currentTarget.scrollTop}px)`;
        }
    }, []);

    return (
        <section className="rounded-[14px] border border-border bg-card p-5 text-card-foreground">
            <div className="flex items-center justify-between">
                <h2 className="font-semibold">Method compilation timeline</h2>
                <div className="flex items-center gap-1">
                    <button
                        type="button"
                        onClick={handleZoomOut}
                        disabled={zoom <= TIMELINE_SCALE.minZoom}
                        aria-label="Zoom out"
                        className="flex size-6 items-center justify-center rounded border border-border text-xs text-muted-foreground hover:bg-muted disabled:opacity-40"
                    >
                        −
                    </button>
                    <button
                        type="button"
                        onClick={handleZoomIn}
                        disabled={zoom >= TIMELINE_SCALE.maxZoom}
                        aria-label="Zoom in"
                        className="flex size-6 items-center justify-center rounded border border-border text-xs text-muted-foreground hover:bg-muted disabled:opacity-40"
                    >
                        +
                    </button>
                </div>
            </div>

            <div className="mt-3 flex max-h-96 overflow-hidden rounded-[10px] border border-border">
                {attempts.length === 0 ? <EmptyState/> : (
                    <>
                        <AttemptList attempts={attempts} listRef={listRef}/>
                        <TimelineTrack attempts={attempts} onScroll={handleTrackScroll} zoom={zoom}/>
                    </>
                )}
            </div>
        </section>
    );
}

type AttemptListProps = {
    attempts: Attempt[];
    listRef: RefObject<HTMLDivElement | null>;
};

function AttemptList({attempts, listRef}: AttemptListProps) {
    return (
        <div className="flex w-70 shrink-0 flex-col overflow-hidden border-r border-border">
            <AttemptListHeader/>
            <div className="min-h-0 flex-1 overflow-hidden">
                <div ref={listRef}>
                    {attempts.map(({key, entry}) => <AttemptRow key={key} entry={entry}/>)}
                </div>
            </div>
        </div>
    );
}

type AttemptRowProps = {
    entry: CompilationTimelineEntry;
};

function AttemptRow({entry}: AttemptRowProps) {
    const compiler = entry.compiler ? classificationBadge(entry.compiler, null) : null;
    const level = entry.level ? levelBadge(entry.level) : null;
    const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
    const currentOutcome = outcome(entry);

    return (
        <div className={cn('border-b border-border/70 last:border-0', ROW_HEIGHT)}>
            <div className={cn('grid h-full items-center gap-1 overflow-hidden px-3', COLUMNS)}>
                <span className="truncate font-mono text-xs font-semibold">
                    {entry.compileId === null ? '—' : `#${entry.compileId}`}
                </span>
                <div className="flex min-w-0 items-center gap-1.5 overflow-hidden">
                    {compiler && <Badge variant="ghost" className={compiler.className}>{compiler.label}</Badge>}
                    {level && <Badge variant="ghost" className={level.className}>{level.label}</Badge>}
                    {!compiler && !level && <span className="text-muted-foreground">-</span>}
                </div>
                <span className={cn('truncate text-xs',
                    entry.compilationKind === 'OSR' ? 'text-foreground' : 'text-muted-foreground')}>
                    {kind ? kind.label : '—'}
                </span>
                <div className="flex items-center justify-end gap-1">
                    <i className={cn('size-1.5 rounded-full', currentOutcome === 'Failed' ?
                        'bg-destructive' : currentOutcome === 'Installed' ? 'bg-success' : 'bg-muted-foreground')}/>
                    <span className={cn('text-xs', currentOutcome === 'Failed' ?
                        'text-destructive' : currentOutcome === 'Installed' ? 'text-success' : 'text-muted-foreground')}>
                        {currentOutcome}
                    </span>
                </div>
            </div>
        </div>
    );
}

type TimelineTrackProps = {
    attempts: Attempt[];
    onScroll: (event: UIEvent<HTMLDivElement>) => void;
    zoom: number;
};

function TimelineTrack({attempts, onScroll, zoom}: TimelineTrackProps) {
    const [containerRef, containerSize] = useContainerSize<HTMLDivElement>();

    const domainMax = useMemo(
        () => computeDomainMax(attempts.map(({entry}) => entry)),
        [attempts],
    );
    const effectiveDomainMax = domainMax > 0 ? domainMax : 1;

    const baseWidth = containerSize.width > 0 ? containerSize.width : 1;
    // zoom is clamped to >= TIMELINE_SCALE.minZoom (1) wherever it's set, so
    // this can only grow the track past the pane's width, never shrink it
    // below — no extra floor needed here.
    const contentWidth = Math.floor(baseWidth * zoom);

    const rowsHeight = attempts.length * ROW_HEIGHT_PX;
    // Same idea vertically: a handful of rows shouldn't leave the right
    // pane shorter than the visible, bordered area on the left.
    const availableRowsHeight = Math.max(0, containerSize.height - RULER_HEIGHT_PX);
    const contentHeight = Math.max(rowsHeight, availableRowsHeight);

    const scale = useMemo<ScaleLinear<number, number>>(
        () => scaleLinear().domain([0, effectiveDomainMax]).range([0, contentWidth]),
        [effectiveDomainMax, contentWidth],
    );

    const tickCount = Math.min(
        TIMELINE_SCALE.maxTickCount,
        Math.max(TIMELINE_SCALE.minTickCount, Math.round(contentWidth / TIMELINE_SCALE.targetPixelsPerTick)),
    );
    const ticks = useMemo(() => scale.ticks(tickCount), [scale, tickCount]);
    const step = ticks.length > 1
        ? ticks[1] - ticks[0]
        : scale.domain()[1];
    const formatTick = useMemo(() => createTickFormatter(step), [step]);

    return (
        <div ref={containerRef} className="min-w-0 flex-1 overflow-auto" onScroll={onScroll}>
            <div style={{width: contentWidth}}>
                <TimeRuler ticks={ticks} scale={scale} formatTick={formatTick}/>
                <div className="relative" style={{height: contentHeight}}>
                    <GridLines ticks={ticks} scale={scale}/>
                    {attempts.map(({key, entry}) => (
                        <TimelineRow key={key} entry={entry} scale={scale} maxPx={contentWidth}/>
                    ))}
                </div>
            </div>
        </div>
    );
}

type TimeRulerProps = {
    ticks: number[];
    scale: ScaleLinear<number, number>;
    formatTick: (value: number) => string;
};

function TimeRuler({ticks, scale, formatTick}: TimeRulerProps) {
    return (
        <div className={cn('sticky top-0 z-10 border-b border-border bg-muted', RULER_HEIGHT)}>
            <div className="relative h-full overflow-hidden">
                {ticks.map((tick, index) => {
                    const shift = index === 0 ? ''
                        : index === ticks.length - 1 ? '-translate-x-full'
                            : '-translate-x-1/2';
                    return (
                        <div
                            key={tick}
                            className="absolute top-0 flex h-full items-center"
                            style={{left: scale(tick)}}
                        >
                            <span
                                className={cn(
                                    shift,
                                    'whitespace-nowrap px-1 text-[10px]',
                                    tick === 0 ? 'font-semibold text-foreground' : 'text-muted-foreground',
                                )}
                            >
                                {formatTick(tick)}
                            </span>
                        </div>
                    );
                })}
            </div>
        </div>
    );
}

type GridLinesProps = {
    ticks: number[];
    scale: ScaleLinear<number, number>;
};

function GridLines({ticks, scale}: GridLinesProps) {
    return (
        <div className="pointer-events-none absolute inset-0 overflow-hidden">
            {ticks.map(tick => (
                <div
                    key={tick}
                    className={cn('absolute inset-y-0 w-px', tick === 0 ? 'bg-border' : 'bg-border/40')}
                    style={{left: scale(tick)}}
                />
            ))}
        </div>
    );
}

type TimelineRowProps = {
    entry: CompilationTimelineEntry;
    scale: ScaleLinear<number, number>;
    maxPx: number;
};

function TimelineRow({entry, scale, maxPx}: TimelineRowProps) {
    return (
        <div className={cn('relative overflow-hidden border-b border-border/70 last:border-0', ROW_HEIGHT)}>
            <CompilationBars entry={entry} scale={scale} maxPx={maxPx}/>
        </div>
    );
}

type CompilationBarsProps = {
    entry: CompilationTimelineEntry;
    scale: ScaleLinear<number, number>;
    maxPx: number;
};

function CompilationBars({entry, scale, maxPx}: CompilationBarsProps) {
    const queueWait = computeInterval(entry.queuedSeconds, entry.compileStartSeconds, scale, maxPx);
    const execution = computeInterval(entry.compileStartSeconds, entry.methodEmitSeconds, scale, maxPx);

    if (!queueWait && !execution) return null;

    return (
        <div className="pointer-events-none absolute inset-0">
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
                    className={cn('absolute top-1/2 -translate-y-1/2 rounded-sm bg-chart-1', BAR_HEIGHT)}
                    style={{left: execution.startPx, width: execution.widthPx}}
                />
            )}
        </div>
    );
}

function EmptyState() {
    return (
        <div
            className="flex min-h-32 w-full items-center justify-center px-3 py-4 text-center text-xs text-muted-foreground">
            No compilation attempts were recorded.
        </div>
    );
}

function AttemptListHeader() {
    return (
        <div className={cn('flex shrink-0 border-b border-border bg-muted px-3', RULER_HEIGHT)}>
            <div
                className={cn('grid w-full items-center gap-1 text-xs uppercase tracking-wider text-muted-foreground', COLUMNS)}>
                <span>ID</span>
                <span>Tier</span>
                <span>Kind</span>
                <span className="text-right">Outcome</span>
            </div>
        </div>
    );
}