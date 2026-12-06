import type {RefObject} from 'react';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {maxZoomForWidth} from '@/features/workbench/methods/details/view/timeline/model/geometry.ts';
import {MAX_CONTENT_WIDTH_PX, TIMELINE_SCALE,} from '../model/constants.ts';

type ZoomControlOptions = {
    viewportWidthForClamp: number;
    viewportRef: RefObject<HTMLDivElement | null>;
    scaleRef: RefObject<ScaleLinear<number, number> | null>;
};

type ZoomAnchor = {
    time: number;
    viewportX: number;
};

export function useZoomControl({viewportWidthForClamp, viewportRef, scaleRef}: ZoomControlOptions) {
    const [zoom, setZoom] = useState(TIMELINE_SCALE.minZoom);
    const zoomRef = useRef(TIMELINE_SCALE.minZoom);
    const zoomAnchorRef = useRef<ZoomAnchor | null>(null);
    const maxZoom = useMemo(
        () => Math.max(
            TIMELINE_SCALE.minZoom,
            maxZoomForWidth(viewportWidthForClamp, TIMELINE_SCALE.maxZoom, MAX_CONTENT_WIDTH_PX),
        ),
        [viewportWidthForClamp],
    );

    const handleZoom = useCallback((factor: number, clientX?: number) => {
        const viewport = viewportRef.current;
        const liveMaxZoom = maxZoomForWidth(viewport?.clientWidth ?? 0, TIMELINE_SCALE.maxZoom, MAX_CONTENT_WIDTH_PX);
        const nextZoom = Math.min(
            Math.max(TIMELINE_SCALE.minZoom, liveMaxZoom),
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

    const resetZoom = useCallback(() => {
        handleZoom(TIMELINE_SCALE.minZoom / zoomRef.current);
    }, [handleZoom]);

    useEffect(() => {
        const nextZoom = Math.min(zoomRef.current, maxZoom);
        if (nextZoom !== zoomRef.current) {
            zoomRef.current = nextZoom;
            setZoom(nextZoom);
        }
    }, [maxZoom]);

    const restoreZoomAnchor = useCallback(() => {
        const anchor = zoomAnchorRef.current;
        if (!anchor) return;

        const viewport = viewportRef.current;
        const scale = scaleRef.current;

        if (viewport && scale) {
            viewport.scrollLeft = Math.max(
                0,
                Math.min(scale(anchor.time) - anchor.viewportX, viewport.scrollWidth - viewport.clientWidth),
            );
        }
        zoomAnchorRef.current = null;
    }, [viewportRef, scaleRef]);

    return {zoom, maxZoom, handleZoom, resetZoom, restoreZoomAnchor};
}
