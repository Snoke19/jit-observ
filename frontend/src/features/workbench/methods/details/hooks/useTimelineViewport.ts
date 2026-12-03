import type {RefObject} from 'react';
import {useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {scaleLinear} from 'd3';

const BASE_PLOT_WIDTH = 1100;
export const PLOT_PADDING_LEFT = 20;
export const MIN_ZOOM = 1;
const MAX_ZOOM = 1000;
// Continuous wheel zoom: each normalized pixel of delta scales the zoom by
// e^(-0.0022), so a 100 px wheel notch feels close to the old fixed 1.25 step
// while trackpad and pinch streams accumulate smoothly instead of in jumps.
const WHEEL_ZOOM_SENSITIVITY = 0.0022;
// Normalization for non-pixel delta modes and a per-event ceiling for momentum spikes.
const WHEEL_LINE_PIXELS = 16;
const WHEEL_PAGE_PIXELS = 400;
const WHEEL_MAX_DELTA = 200;

/** Where a zoom keeps its content: `time` must land at `viewportX` px after the re-render. */
type ZoomAnchor = {
    time: number;
    viewportX: number;
};

/** Continuous zoom factor for one wheel event; scrolling down (positive deltaY) zooms out. */
function wheelZoomFactor(event: WheelEvent): number {
    const pixelsPerUnit = event.deltaMode === 1 ? WHEEL_LINE_PIXELS : event.deltaMode === 2 ? WHEEL_PAGE_PIXELS : 1;
    const delta = Math.max(-WHEEL_MAX_DELTA, Math.min(WHEEL_MAX_DELTA, event.deltaY * pixelsPerUnit));
    return Math.exp(-delta * WHEEL_ZOOM_SENSITIVITY);
}

/**
 * The plot width visible in the scroll viewport. The viewport spans exactly the
 * plot area — the label column is a separate region left of it — so this is the
 * viewport width itself. Falls back to the base width while the viewport is
 * unmounted or unmeasured (jsdom clientWidth is 0) so the timeline still lays out.
 */
function readVisiblePlotWidth(viewport: HTMLDivElement | null): number {
    if (!viewport) return BASE_PLOT_WIDTH;
    return viewport.clientWidth > 0 ? viewport.clientWidth : BASE_PLOT_WIDTH;
}

type TimelineViewportOptions = {
    /** The timeline's maximum timestamp; the scale domain is [0, timeEnd]. */
    timeEnd: number;
    /** True while the plot svg is mounted; Ctrl/⌘+wheel zoom only attaches to it then. */
    hasPlot: boolean;
    /** The plot svg element; Ctrl/⌘+wheel zoom listens for wheel events on it. */
    plotSvgRef: RefObject<SVGSVGElement | null>;
};

export type TimelineViewport = {
    /** Multiplicative zoom on the base plot width; only explicit zooms change it. */
    zoom: number;
    /** Plot width at the current zoom: the scale range end and every full-width element. */
    plotWidth: number;
    /** D3 linear scale mapping log-relative seconds to plot-local SVG x. */
    xScale: ScaleLinear<number, number>;
    scrollLeft: number;
    /** Vertical scroll position; the label column offsets by it to stay row-aligned. */
    scrollTop: number;
    viewportWidth: number;
    /** Attach to the scroll-area viewport element. */
    scrollRef: RefObject<HTMLDivElement | null>;
    /** Attach to the viewport's onScroll to keep the visible window current. */
    onViewportScroll: () => void;
    /** Zoom by `factor`, anchored at the cursor (or the plot center when no cursor). */
    setZoomAround: (factor: number, clientX?: number) => void;
    /** Back to the base scale at scroll 0. */
    resetZoom: () => void;
    /** Zoom so `spanSeconds` fits the visible plot width, centering `centerTime` in it. */
    focusSpan: (spanSeconds: number, centerTime: number) => void;
};

/**
 * The scrollable, zoomable plot viewport behind MethodTimeline: the D3 time
 * scale its zoom determines, scroll tracking for the visible window, and the
 * anchored zoom commit shared by Ctrl+wheel, the buttons, Reset and marker
 * focus. Horizontal scrolling stays native (the scroll area's scrollbar);
 * zooming multiplies the plot width, so scrollbar and plot move together.
 *
 * Zooms never write scroll state directly: they store a ZoomAnchor (a time that
 * must land at a viewport x) and the layout effect below applies it right after
 * the re-render with the new scale. That keeps the cursor-anchored math exact
 * even when several wheel events land inside one React commit, and lets every
 * zoom entry point share one commit path.
 *
 * The gesture handling is deliberately hand-rolled instead of d3-zoom: d3-zoom
 * drives a transform (scale + translate) on SVG content and owns the wheel and
 * drag gestures, while this timeline zooms by growing the plot width and moves
 * horizontally with the scroll area's NATIVE scrollbar beside a fixed label
 * column. Adopting it would mean either replacing native scrolling with SVG
 * transforms — abandoning the scrollbar and the label region's alignment — or
 * keeping the scrollbar and fighting d3-zoom's internal transform state on
 * every non-wheel zoom path (buttons, Reset, marker focus). The single
 * commitZoom/ZoomAnchor path below provides the same guarantees (exact cursor
 * anchoring, stable accumulation across rapid wheel events, clamped bounds)
 * with the scroll position as the only horizontal truth.
 */
export function useTimelineViewport({timeEnd, hasPlot, plotSvgRef}: TimelineViewportOptions): TimelineViewport {
    // The time scale is constant at the base plot width; only explicit zoom changes it.
    const [zoom, setZoom] = useState(1);
    // Mirror of the zoom state that includes not-yet-committed updates, so rapid
    // wheel events accumulate precisely and boundary events can no-op cleanly.
    const zoomRef = useRef(1);
    const [scrollLeft, setScrollLeft] = useState(0);
    const [scrollTop, setScrollTop] = useState(0);
    const [viewportWidth, setViewportWidth] = useState(BASE_PLOT_WIDTH);
    const scrollRef = useRef<HTMLDivElement>(null);
    const zoomAnchorRef = useRef<ZoomAnchor | null>(null);

    const plotWidth = BASE_PLOT_WIDTH * zoom;
    // The domain starts at 0 and ends at the timeline's maximum timestamp (timeEnd
    // carries the existing 2% right margin so the last marker stays reachable); the
    // range is the available plot width.
    const xScale = useMemo<ScaleLinear<number, number>>(
        () => scaleLinear().domain([0, timeEnd]).range([PLOT_PADDING_LEFT, plotWidth]),
        [timeEnd, plotWidth],
    );

    /** Reads the live scroll position and viewport size into state. */
    const syncViewport = useCallback(() => {
        const viewport = scrollRef.current;
        if (!viewport) return;
        setScrollLeft(viewport.scrollLeft);
        setScrollTop(viewport.scrollTop);
        setViewportWidth(readVisiblePlotWidth(viewport));
    }, []);

    // After every zoom-driven geometry change, apply the pending anchor with the
    // new scale, then re-sync the visible window (and with it the tick range).
    useLayoutEffect(() => {
        const viewport = scrollRef.current;
        if (!viewport) return;

        const anchor = zoomAnchorRef.current;
        if (anchor) {
            viewport.scrollLeft = Math.max(0, xScale(anchor.time) - anchor.viewportX);
            zoomAnchorRef.current = null;
        }
        syncViewport();
    }, [syncViewport, xScale]);

    // Window resizes, sidebar toggles and parent layout changes resize the
    // viewport without any scroll or zoom event; the visible window and tick
    // range must track the real viewport size, not the last measurement. The
    // effect re-runs when the plot appears: an initial empty render has no
    // scroll viewport to observe yet.
    useEffect(() => {
        if (typeof ResizeObserver === 'undefined') return;

        const observer = new ResizeObserver(syncViewport);
        if (scrollRef.current) observer.observe(scrollRef.current);
        return () => observer.disconnect();
    }, [hasPlot, syncViewport]);

    /**
     * The one zoom write path: stores the anchor for the next render, updates
     * the mirror and commits the state. A no-op when the zoom is unchanged, so
     * clamped events leave no anchor behind for an unrelated later render.
     */
    const commitZoom = useCallback((nextZoom: number, anchor: ZoomAnchor | null) => {
        if (nextZoom === zoomRef.current) return;
        zoomAnchorRef.current = anchor;
        zoomRef.current = nextZoom;
        setZoom(nextZoom);
    }, []);

    const setZoomAround = useCallback((factor: number, clientX?: number) => {
        const nextZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoomRef.current * factor));
        if (nextZoom === zoomRef.current) return;

        const viewport = scrollRef.current;
        if (!viewport) {
            commitZoom(nextZoom, null);
            return;
        }

        const bounds = viewport.getBoundingClientRect();
        const viewportX = clientX === undefined
            ? Math.max(0, viewport.clientWidth / 2)
            : Math.max(0, Math.min(viewport.clientWidth, clientX - bounds.left));
        const contentX = viewport.scrollLeft + viewportX;

        commitZoom(nextZoom, {time: Math.max(0, xScale.invert(contentX)), viewportX});
    }, [commitZoom, xScale]);

    function resetZoom() {
        if (scrollRef.current) scrollRef.current.scrollLeft = 0;
        if (zoomRef.current === 1) {
            // Only the scroll position is off; nothing will re-render, so clear
            // the anchor instead of leaving it for a later render to apply.
            zoomAnchorRef.current = null;
            return;
        }
        commitZoom(1, {time: 0, viewportX: PLOT_PADDING_LEFT});
    }

    /** Zoom that fits `spanSeconds` into the visible plot width, clamped to the bounds. */
    function zoomForSpan(spanSeconds: number): number {
        const baseSecondsToPx = (BASE_PLOT_WIDTH - PLOT_PADDING_LEFT) / timeEnd;
        const visiblePlotWidth = readVisiblePlotWidth(scrollRef.current);
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, visiblePlotWidth / (spanSeconds * baseSecondsToPx)));
    }

    /** Applies a computed focus: zoom, then place `centerTime` at the middle of the visible plot. */
    function applyFocus(targetZoom: number, centerTime: number) {
        const viewport = scrollRef.current;
        if (!viewport) return;
        const centerViewportX = readVisiblePlotWidth(viewport) / 2;

        if (targetZoom === zoomRef.current) {
            // Already at the target zoom: nothing will re-render, so scroll here
            // and clear the anchor instead of leaving it for a later render.
            viewport.scrollLeft = Math.max(0, xScale(centerTime) - centerViewportX);
            zoomAnchorRef.current = null;
            return;
        }

        // Same anchor mechanism as the zoom buttons and Ctrl+wheel: after the
        // re-render, the center time lands mid-plot (clamped at the edges).
        commitZoom(targetZoom, {time: centerTime, viewportX: centerViewportX});
    }

    function focusSpan(spanSeconds: number, centerTime: number) {
        applyFocus(zoomForSpan(spanSeconds), centerTime);
    }

    // Ctrl/⌘ + wheel zooms the plot; plain wheel events keep their browser
    // scrolling, so they are never prevented here.
    useEffect(() => {
        const svg = plotSvgRef.current;
        if (!hasPlot || !svg) return;

        function onWheel(event: WheelEvent) {
            if (!event.ctrlKey && !event.metaKey) return;
            event.preventDefault();
            setZoomAround(wheelZoomFactor(event), event.clientX);
        }

        svg.addEventListener('wheel', onWheel, {passive: false});
        return () => svg.removeEventListener('wheel', onWheel);
    }, [hasPlot, plotSvgRef, setZoomAround]);

    return {
        zoom,
        plotWidth,
        xScale,
        scrollLeft,
        scrollTop,
        viewportWidth,
        scrollRef,
        onViewportScroll: syncViewport,
        setZoomAround,
        resetZoom,
        focusSpan,
    };
}
