import type {RefObject} from 'react';
import {useCallback, useEffect, useRef, useState} from 'react';

/**
 * rAF-throttled mirror of the viewport's scrollLeft as React state (for
 * recomputing ruler ticks etc.), plus a passthrough for any other per-scroll
 * side effect (e.g. syncing the row list's transform) that should run every
 * frame rather than only on the throttled cadence.
 */
export function useScrollTracking({
                                      viewportRef,
                                      onScroll,
                                  }: {
    viewportRef: RefObject<HTMLDivElement | null>;
    onScroll: () => void;
}) {
    const [scrollLeft, setScrollLeft] = useState(0);
    const rafRef = useRef<number | null>(null);

    const handleScroll = useCallback(() => {
        onScroll();
        if (rafRef.current !== null) return;
        rafRef.current = requestAnimationFrame(() => {
            rafRef.current = null;
            const viewport = viewportRef.current;
            if (viewport) setScrollLeft(viewport.scrollLeft);
        });
    }, [onScroll, viewportRef]);

    useEffect(() => () => {
        if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
    }, []);

    return {scrollLeft, handleScroll};
}
