import type {RefObject} from 'react';
import {useCallback, useEffect, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {maxZoomForWidth} from '@/features/workbench/methods/details/view/timeline/model/geometry.ts';
import {MAX_CONTENT_WIDTH_PX, TIMELINE_SCALE} from '../model/constants.ts';

type ZoomControlOptions = {
    viewportWidthForClamp: number;
    viewportRef: RefObject<HTMLDivElement | null>;
    scaleRef: RefObject<ScaleLinear<number, number> | null>;
};

/**
 * Owns the zoom level and zoom-anchor behavior.
 *
 * The caller owns the viewport and scale. When zoom changes, the caller
 * recomputes the scale and updates scaleRef in a layout effect. This hook
 * then restores the scroll position in a passive effect, keeping the
 * selected time at the same viewport position.
 */
export function useZoomControl({viewportWidthForClamp, viewportRef, scaleRef}: ZoomControlOptions) {
    const [zoom, setZoom] = useState(TIMELINE_SCALE.minZoom);
    const zoomRef = useRef(TIMELINE_SCALE.minZoom);
    const zoomAnchorRef = useRef<{ time: number; viewportX: number } | null>(null);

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
    }, [viewportRef, scaleRef]);

    /** Back to TIMELINE_SCALE.minZoom (100%), using the live zoom level. */
    const resetZoom = useCallback(() => {
        handleZoom(TIMELINE_SCALE.minZoom / zoomRef.current);
    }, [handleZoom]);

    // Clamp zoom down if the viewport has shrunk enough that the current
    // zoom would now exceed what maxZoomForWidth allows.
    useEffect(() => {
        const maxZoom = Math.max(
            TIMELINE_SCALE.minZoom,
            maxZoomForWidth(viewportWidthForClamp, TIMELINE_SCALE.maxZoom, MAX_CONTENT_WIDTH_PX),
        );
        const nextZoom = Math.min(zoomRef.current, maxZoom);
        if (nextZoom !== zoomRef.current) {
            zoomRef.current = nextZoom;
            setZoom(nextZoom);
        }
    }, [viewportWidthForClamp]);

    // Runs after zoom changes and needs scaleRef to already hold the new
    // zoom's scale. TimelineViewport (the child that owns scaleRef) sets it
    // in a layout effect, which runs before this passive effect, so it is
    // current here. Keep that assignment in TimelineViewport (see its
    // `scaleRef.current = scale`); moving it up a level or into render
    // breaks zoom-to-cursor silently.
    useEffect(() => {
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
    }, [zoom, viewportRef, scaleRef]);

    return {zoom, handleZoom, resetZoom};
}
