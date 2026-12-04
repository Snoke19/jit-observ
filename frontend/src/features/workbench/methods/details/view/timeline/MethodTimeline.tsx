import type {RefObject} from 'react';
import {useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {scaleLinear} from 'd3';
import {cn} from 'cn';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {computeDomainMax, maxZoomForWidth} from '../../hooks/intervalGeometry.ts';
import type {Attempt} from './types.ts';
import {AttemptList} from './AttemptList.tsx';
import {ROW_HEIGHT_PX, RULER_HEIGHT_PX} from './const.ts';
import {EmptyState} from './EmptyState.tsx';
import {
    computeRulerTicks,
    createMinorTickFormatter,
    createTickFormatter,
    type RulerTickModel,
    type TimeUnit,
} from './ruler.ts';
import {TimelineRow} from "@/features/workbench/methods/details/view/timeline/TimelineRow.tsx";
import {TimelineGridLines} from "@/features/workbench/methods/details/view/timeline/TimelineGridLines.tsx";
import {TimeRuler} from "@/features/workbench/methods/details/view/timeline/TimeRuler.tsx";

type MethodTimelineProps = {
    entries: CompilationTimelineEntry[];
};

const WHEEL_ZOOM_SENSITIVITY = 0.0022;
const WHEEL_LINE_PIXELS = 16;
const WHEEL_PAGE_PIXELS = 400;
const WHEEL_MAX_DELTA = 200;
const MAX_CONTENT_WIDTH_PX = 16_000_000;
const TICK_PAD_PX = 48;
const TICK_PAD_VIEWPORT_FRACTION = 0.15;
const MINOR_LABEL_SPACING_PX = 24;
const MIN_GRID_MINOR_SPACING_PX = 12;
const PLOT_PADDING_RIGHT_PX = 24;
const HOVER_HIDE_DELAY_MS = 60;
const ZOOM_BUTTON_CLASS = 'flex h-6 items-center justify-center rounded-md border border-border '
    + 'bg-background text-sm leading-none text-muted-foreground transition-colors select-none '
    + 'hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 '
    + 'focus-visible:ring-ring disabled:pointer-events-none disabled:opacity-40';

const TIMELINE_SCALE = {
    minZoom: 1,
    maxZoom: 4096,
    zoomStepFactor: 1.5,
    targetPixelsPerTick: 80,
    minTickCount: 2,
    maxTickCount: 40,
};

function attemptKey(entry: CompilationTimelineEntry, index: number): string {
    return entry.compileId !== null ? String(entry.compileId) : `attempt-${index}`;
}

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

function formatCrosshairTime(value: number, unit: TimeUnit): string {
    if (!Number.isFinite(value)) return '—';
    const scaledValue = value * unit.factor;
    if (!Number.isFinite(scaledValue)) return `${value.toExponential(2)} s`;
    const decimals = unit.suffix === 'ms' ? 1 : unit.suffix === 's' ? 3 : 2;
    return `${scaledValue.toFixed(decimals)} ${unit.suffix}`;
}

function useContainerSize<T extends HTMLElement>(): [RefObject<T | null>, { width: number; height: number }] {
    const ref = useRef<T>(null);
    const [size, setSize] = useState({width: 0, height: 0});

    useLayoutEffect(() => {
        const el = ref.current;
        if (!el) return;
        const update = (width: number, height: number) => {
            setSize(prev => (prev.width === width && prev.height === height ? prev : {width, height}));
        };
        update(el.clientWidth, el.clientHeight);
        if (typeof ResizeObserver === 'undefined') return;
        const observer = new ResizeObserver(() => update(el.clientWidth, el.clientHeight));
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
    const [hoverEntry, setHoverEntry] = useState<CompilationTimelineEntry | null>(null);
    const zoomRef = useRef(TIMELINE_SCALE.minZoom);
    const frameRef = useRef<HTMLDivElement>(null);
    const viewportRef = useRef<HTMLDivElement>(null);
    const scaleRef = useRef<ScaleLinear<number, number> | null>(null);
    const zoomAnchorRef = useRef<{ time: number; viewportX: number } | null>(null);
    const listRef = useRef<HTMLDivElement>(null);
    const pointerRef = useRef<{ x: number; y: number }>({x: 0, y: 0});
    const popoverRef = useRef<HTMLDivElement>(null);
    const hoverTimeoutRef = useRef<ReturnType<typeof setTimeout> | null>(null);

    const handleZoom = useCallback((factor: number, clientX?: number) => {
        const viewport = viewportRef.current;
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

    const placePopover = useCallback(() => {
        const el = popoverRef.current;
        if (!el) return;
        const {x, y} = pointerRef.current;
        const pad = 14;
        const {width, height} = el.getBoundingClientRect();
        let left = x + pad;
        let top = y + pad;
        if (left + width > window.innerWidth - 8) left = x - width - pad;
        if (top + height > window.innerHeight - 8) top = y - height - pad;
        el.style.left = `${Math.max(8, left)}px`;
        el.style.top = `${Math.max(8, top)}px`;
    }, []);

    const handleHover = useCallback((entry: CompilationTimelineEntry | null, x: number, y: number) => {
        pointerRef.current = {x, y};
        if (entry !== null) {
            if (hoverTimeoutRef.current !== null) {
                clearTimeout(hoverTimeoutRef.current);
                hoverTimeoutRef.current = null;
            }
            setHoverEntry(prev => (prev === entry ? prev : entry));
        } else {
            if (hoverTimeoutRef.current === null) {
                hoverTimeoutRef.current = setTimeout(() => {
                    setHoverEntry(null);
                    hoverTimeoutRef.current = null;
                }, HOVER_HIDE_DELAY_MS);
            }
        }
        placePopover();
    }, [placePopover]);

    useLayoutEffect(() => {
        if (hoverEntry) placePopover();
    }, [hoverEntry, placePopover]);

    useEffect(() => {
        if (attempts.length === 0) setHoverEntry(null);
    }, [attempts.length]);

    useEffect(() => () => {
        if (hoverTimeoutRef.current !== null) clearTimeout(hoverTimeoutRef.current);
    }, []);

    useEffect(() => {
        const frame = frameRef.current;
        if (!frame) return;

        const handleWheel = (event: WheelEvent) => {
            const viewport = viewportRef.current;
            if (!viewport) return;
            if (event.ctrlKey || event.metaKey) {
                event.preventDefault();
                handleZoom(wheelZoomFactor(event), event.clientX);
                return;
            }
            if (event.target instanceof Node && viewport.contains(event.target)) return;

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
                        <AttemptList
                            attempts={attempts}
                            listRef={listRef}
                            onHover={handleHover}
                        />
                        <TimelineTrack
                            attempts={attempts}
                            onScroll={syncListPosition}
                            viewportRef={viewportRef}
                            scaleRef={scaleRef}
                            zoom={zoom}
                            onViewportWidthChange={setViewportWidth}
                            onHover={handleHover}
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
    onHover: (entry: CompilationTimelineEntry | null, x: number, y: number) => void;
};

function TimelineTrack({
                           attempts,
                           onScroll,
                           viewportRef,
                           scaleRef,
                           zoom,
                           onViewportWidthChange,
                           onHover,
                       }: TimelineTrackProps) {
    const [containerRef, containerSize] = useContainerSize<HTMLDivElement>();
    const [scrollLeft, setScrollLeft] = useState(0);
    const [crosshair, setCrosshair] = useState<{ x: number; time: number } | null>(null);
    const scrollRafRef = useRef<number | null>(null);
    const crosshairRafRef = useRef<number | null>(null);
    const lastPointerRef = useRef<{ x: number; y: number } | null>(null);

    const setElement = useCallback((element: HTMLDivElement | null) => {
        containerRef.current = element;
        viewportRef.current = element;
    }, [containerRef, viewportRef]);

    useLayoutEffect(() => {
        onViewportWidthChange(containerSize.width);
    }, [containerSize.width, onViewportWidthChange]);

    const handleScroll = useCallback(() => {
        onScroll();
        if (scrollRafRef.current !== null) return;
        scrollRafRef.current = requestAnimationFrame(() => {
            scrollRafRef.current = null;
            const viewport = viewportRef.current;
            if (viewport) setScrollLeft(viewport.scrollLeft);
        });
    }, [onScroll, viewportRef]);

    const handlePointerMove = useCallback((event: React.PointerEvent<HTMLDivElement>) => {
        lastPointerRef.current = {x: event.clientX, y: event.clientY};
        if (crosshairRafRef.current !== null) return;
        crosshairRafRef.current = requestAnimationFrame(() => {
            crosshairRafRef.current = null;
            const viewport = viewportRef.current;
            const pointer = lastPointerRef.current;
            const currentScale = scaleRef.current;
            if (!viewport || !pointer || !currentScale) return;
            const rect = viewport.getBoundingClientRect();
            const contentX = pointer.x - rect.left + viewport.scrollLeft;
            const viewportY = pointer.y - rect.top;
            let entry: CompilationTimelineEntry | null = null;
            if (viewportY >= RULER_HEIGHT_PX) {
                const rowIndex = Math.floor((viewportY + viewport.scrollTop - RULER_HEIGHT_PX) / ROW_HEIGHT_PX);
                if (rowIndex >= 0 && rowIndex < attempts.length) entry = attempts[rowIndex].entry;
            }
            setCrosshair({x: contentX, time: currentScale.invert(contentX)});
            onHover(entry, pointer.x, pointer.y);
        });
    }, [attempts, onHover, scaleRef, viewportRef]);

    const handlePointerLeave = useCallback(() => {
        if (crosshairRafRef.current !== null) {
            cancelAnimationFrame(crosshairRafRef.current);
            crosshairRafRef.current = null;
        }
        lastPointerRef.current = null;
        setCrosshair(null);
        onHover(null, 0, 0);
    }, [onHover]);

    useEffect(() => () => {
        if (scrollRafRef.current !== null) cancelAnimationFrame(scrollRafRef.current);
        if (crosshairRafRef.current !== null) cancelAnimationFrame(crosshairRafRef.current);
    }, []);

    const effectiveDomainMax = useMemo(
        () => computeDomainMax(attempts.map(({entry}) => entry)),
        [attempts],
    );

    const baseWidth = containerSize.width > 0 ? containerSize.width : 1;
    const contentWidth = Math.min(MAX_CONTENT_WIDTH_PX, Math.floor(baseWidth * zoom));

    const rowsHeight = attempts.length * ROW_HEIGHT_PX;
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

    const tickPadPx = Math.max(TICK_PAD_PX, Math.round(containerSize.width * TICK_PAD_VIEWPORT_FRACTION));

    const rulerTicks = useMemo<RulerTickModel>(
        () => computeRulerTicks(
            scale,
            {scrollLeft, viewportWidth: containerSize.width, contentWidth},
            tickPadPx,
            {
                targetPixelsPerTick: TIMELINE_SCALE.targetPixelsPerTick,
                minTickCount: TIMELINE_SCALE.minTickCount,
                maxTickCount: TIMELINE_SCALE.maxTickCount,
            },
        ),
        [scale, scrollLeft, containerSize.width, contentWidth, tickPadPx],
    );

    // Both formatters take rulerTicks.unit (the zoom-driven ms/s/min choice),
    // not something re-derived from step/minorStep -- see computeRulerTicks.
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

    // Same unit as the ruler ticks above, so the hover readout never
    // disagrees with the ruler it's hovering over.
    const crosshairModel = crosshair
        ? {x: crosshair.x, label: formatCrosshairTime(crosshair.time, rulerTicks.unit)}
        : null;

    return (
        <div ref={setElement}
             role="region"
             aria-label="Compilation timeline track"
             tabIndex={0}
             className="min-w-0 flex-1 overflow-auto overscroll-contain focus-visible:outline-none focus-visible:ring-2
             focus-visible:ring-inset focus-visible:ring-ring"
             onScroll={handleScroll}
             onPointerMove={handlePointerMove}
             onPointerLeave={handlePointerLeave}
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
                    crosshair={crosshairModel}
                />
                <div className="relative" style={{height: contentHeight}}>
                    <TimelineGridLines majorTicks={rulerTicks.majors} minorTicks={gridMinorTicks} timeScale={scale}/>
                    {attempts.map(({key, entry}) => (
                        <TimelineRow key={key} compilation={entry} timeScale={scale} timelineWidthPx={contentWidth}/>
                    ))}
                    {crosshair && (
                        <div className="pointer-events-none absolute inset-y-0 z-10 w-px bg-foreground/40"
                             style={{left: crosshair.x}}/>
                    )}
                </div>
            </div>
        </div>
    );
}
