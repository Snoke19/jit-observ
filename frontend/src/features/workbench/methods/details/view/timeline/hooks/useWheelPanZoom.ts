import type {RefObject} from 'react';
import {useEffect} from 'react';

const WHEEL_ZOOM_SENSITIVITY = 0.0022;
const WHEEL_LINE_PIXELS = 16;
const WHEEL_PAGE_PIXELS = 400;
const WHEEL_MAX_DELTA = 200;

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

/**
 * Attaches a native (non-passive) wheel listener on frameRef: ctrl/cmd+wheel
 * zooms around the cursor; plain wheel outside the scrollable viewport pans
 * it (so e.g. scrolling over the row list on the left still moves the track).
 */
export function useWheelPanZoom({
                                    frameRef,
                                    viewportRef,
                                    onZoom,
                                }: {
    frameRef: RefObject<HTMLDivElement | null>;
    viewportRef: RefObject<HTMLDivElement | null>;
    onZoom: (factor: number, clientX?: number) => void;
}) {
    useEffect(() => {
        const frame = frameRef.current;
        if (!frame) return;

        const handleWheel = (event: WheelEvent) => {
            const viewport = viewportRef.current;
            if (!viewport) return;
            if (event.ctrlKey || event.metaKey) {
                event.preventDefault();
                onZoom(wheelZoomFactor(event), event.clientX);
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
    }, [frameRef, viewportRef, onZoom]);
}
