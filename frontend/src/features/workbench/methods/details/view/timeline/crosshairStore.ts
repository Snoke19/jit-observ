import {useSyncExternalStore} from 'react';

export type CrosshairStore = {
    set: (x: number | null) => void;
    useCrosshair: () => number | null;
};

/**
 * Content-space x of the crosshair, shared by the ruler label and the plot
 * line. A store instead of state in TimelineTrack so a pointer move re-renders
 * only those two leaves, never the whole chart. Holds x only: the time is
 * derived from the current scale at render, so zooming cannot leave a stale
 * readout behind. Same shape as createItemDialogStore.
 */
export function createCrosshairStore(): CrosshairStore {
    let x: number | null = null;
    const listeners = new Set<() => void>();

    const set = (next: number | null) => {
        if (next === x) return;
        x = next;
        listeners.forEach(listener => listener());
    };

    const subscribe = (listener: () => void) => {
        listeners.add(listener);
        return () => listeners.delete(listener);
    };
    const getSnapshot = () => x;

    function useCrosshair(): number | null {
        return useSyncExternalStore(subscribe, getSnapshot);
    }

    return {set, useCrosshair};
}
