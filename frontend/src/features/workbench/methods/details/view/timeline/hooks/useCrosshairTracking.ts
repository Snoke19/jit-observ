import type {RefObject} from 'react';
import {useEffect} from 'react';
import type {CrosshairStore} from '../crosshairStore.ts';

/**
 * rAF-throttled pointer tracking that writes the content-space crosshair
 * position into a store instead of React state, so moving the pointer does not
 * re-render the timeline. The listener is attached once in an effect because
 * the handler only writes to the store and needs no React state.
 */
export function useCrosshairTracking({store, viewportRef}: {
    store: CrosshairStore;
    viewportRef: RefObject<HTMLDivElement | null>;
}) {
    useEffect(() => {
        const viewport = viewportRef.current;
        if (!viewport) return;

        let rafRef: number | null = null;
        let lastPointer: { x: number; y: number } | null = null;

        const handlePointerMove = (event: PointerEvent) => {
            lastPointer = {x: event.clientX, y: event.clientY};
            if (rafRef !== null) return;
            rafRef = requestAnimationFrame(() => {
                rafRef = null;
                const pointer = lastPointer;
                if (!pointer) return;
                const rect = viewport.getBoundingClientRect();
                store.set(pointer.x - rect.left + viewport.scrollLeft);
            });
        };

        const handlePointerLeave = () => {
            if (rafRef !== null) {
                cancelAnimationFrame(rafRef);
                rafRef = null;
            }
            lastPointer = null;
            store.set(null);
        };

        viewport.addEventListener('pointermove', handlePointerMove);
        viewport.addEventListener('pointerleave', handlePointerLeave);
        return () => {
            viewport.removeEventListener('pointermove', handlePointerMove);
            viewport.removeEventListener('pointerleave', handlePointerLeave);
            if (rafRef !== null) cancelAnimationFrame(rafRef);
        };
    }, [store, viewportRef]);
}
