import type {RefObject} from 'react';
import {useEffect, useRef, useState} from 'react';

/**
 * Tracks an element's content box with a ResizeObserver and re-renders only
 * when the measured size actually changed.
 */
export function useContainerSize<T extends HTMLElement>(): [RefObject<T | null>, { width: number; height: number }] {
    const ref = useRef<T>(null);
    const [size, setSize] = useState({width: 0, height: 0});

    useEffect(() => {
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
