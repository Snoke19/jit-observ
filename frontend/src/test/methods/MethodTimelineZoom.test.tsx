import {act, cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
});

class TestResizeObserver implements ResizeObserver {
    static instances: TestResizeObserver[] = [];
    private readonly callback: ResizeObserverCallback;

    constructor(callback: ResizeObserverCallback) {
        this.callback = callback;
        TestResizeObserver.instances.push(this);
    }

    observe() {
    }

    unobserve() {
    }

    disconnect() {
    }

    resize(width: number, height = 400) {
        const entry = {contentRect: {width, height}} as ResizeObserverEntry;
        this.callback([entry], this);
    }
}

function makeEntry(): CompilationTimelineEntry {
    return {
        compileId: '1',
        failureReason: null,
        failed: false,
        stale: false,
        emitted: true,
        compiler: 'C2',
        compilationKind: null,
        level: 'LEVEL_4',
        queuedSeconds: 0,
        compileStartSeconds: 5,
        methodEmitSeconds: 10,
        iicount: null,
        nativeSize: null,
    };
}

function contentWidth(viewport: HTMLDivElement): number {
    const match = viewport.firstElementChild?.getAttribute('style')?.match(/width:\s*([\d.]+)px/);
    return Number.parseFloat(match?.[1] ?? '500');
}

describe('MethodTimeline zoom', () => {
    it('zooms only on touchpad-style pinch events and anchors to the pointer', () => {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
            configurable: true,
            get() {
                return this.classList.contains('overflow-auto') ? 500 : 0;
            },
        });
        const {container} = render(<MethodTimeline entries={[makeEntry()]}/>);
        const viewport = container.querySelector<HTMLDivElement>('.overflow-auto')!;
        Object.defineProperty(viewport, 'getBoundingClientRect', {
            value: () => ({
                left: 100,
                right: 600,
                top: 0,
                bottom: 400,
                width: 500,
                height: 400,
                x: 100,
                y: 0,
                toJSON: () => ({})
            }),
        });
        Object.defineProperty(viewport, 'scrollWidth', {
            configurable: true,
            get: () => contentWidth(viewport),
        });

        const timeAt = (x: number) => ((viewport.scrollLeft + x) / contentWidth(viewport)) * 10;

        const plainWheel = new WheelEvent('wheel', {deltaY: -100, clientX: 400, bubbles: true, cancelable: true});
        viewport.dispatchEvent(plainWheel);
        expect(contentWidth(viewport)).toBe(500);
        expect(plainWheel.defaultPrevented).toBe(false);

        const pinch = new WheelEvent('wheel', {
            deltaY: -100,
            clientX: 400,
            ctrlKey: true,
            bubbles: true,
            cancelable: true,
        });
        viewport.dispatchEvent(pinch);
        expect(pinch.defaultPrevented).toBe(true);
        expect(timeAt(300)).toBeCloseTo(6, 5);

        fireEvent.wheel(viewport, {deltaY: 100, clientX: 400, ctrlKey: true});
        expect(timeAt(300)).toBeCloseTo(6, 5);

        expect(screen.getByRole('button', {name: 'Zoom in'})).toHaveProperty('disabled', false);
        expect(screen.getByRole('button', {name: 'Zoom out'})).toHaveProperty('disabled', true);
    });

    it('clamps wheel zoom to the existing limits', () => {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
            configurable: true,
            get() {
                return this.classList.contains('overflow-auto') ? 500 : 0;
            },
        });
        const {container} = render(<MethodTimeline entries={[makeEntry()]}/>);
        const viewport = container.querySelector<HTMLDivElement>('.overflow-auto')!;

        for (let i = 0; i < 20; i += 1) {
            fireEvent.wheel(viewport, {deltaY: -200, clientX: 250, ctrlKey: true});
        }
        expect(contentWidth(viewport)).toBe(2_048_000);

        for (let i = 0; i < 20; i += 1) {
            fireEvent.wheel(viewport, {deltaY: 200, clientX: 250, ctrlKey: true});
        }
        expect(contentWidth(viewport)).toBe(500);
    });

    it('clamps the displayed zoom when a resize would exceed the content width limit', () => {
        let viewportWidth = 12_000;
        TestResizeObserver.instances = [];
        vi.stubGlobal('ResizeObserver', TestResizeObserver);
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
            configurable: true,
            get() {
                return this.classList.contains('overflow-auto') ? viewportWidth : 0;
            },
        });
        const {container} = render(<MethodTimeline entries={[makeEntry()]}/>);
        const viewport = container.querySelector<HTMLDivElement>('.overflow-auto')!;
        const zoomIn = screen.getByRole('button', {name: 'Zoom in'}) as HTMLButtonElement;

        for (let index = 0; index < 30 && !zoomIn.disabled; index += 1) {
            fireEvent.click(zoomIn);
        }
        expect(contentWidth(viewport)).toBe(16_000_000);
        expect(zoomIn.disabled).toBe(true);

        viewportWidth = 20_000;
        act(() => TestResizeObserver.instances.at(-1)?.resize(viewportWidth));
        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('80000%');
        expect(contentWidth(viewport)).toBe(16_000_000);
        expect(zoomIn.disabled).toBe(true);

        viewportWidth = 5_000;
        act(() => TestResizeObserver.instances.at(-1)?.resize(viewportWidth));
        expect(zoomIn.disabled).toBe(false);
        fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));
        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('100%');
        expect(contentWidth(viewport)).toBe(viewportWidth);
    });

    it('renders safely at zero width and adopts the measured scale when the viewport appears', () => {
        TestResizeObserver.instances = [];
        vi.stubGlobal('ResizeObserver', TestResizeObserver);
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
            configurable: true,
            value: 0,
        });
        const {container} = render(<MethodTimeline entries={[makeEntry()]}/>);
        const viewport = container.querySelector<HTMLDivElement>('.overflow-auto')!;

        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('100%');
        expect(container.innerHTML).not.toMatch(/NaN|Infinity/);
        act(() => TestResizeObserver.instances.at(-1)?.resize(500));

        expect(contentWidth(viewport)).toBe(500);
        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('100%');
    });
});
