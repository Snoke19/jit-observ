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
    it('zooms only on touchpad-style pinch events and restores the displayed scale on zoom out', () => {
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
        act(() => {
            viewport.dispatchEvent(pinch);
        });
        expect(pinch.defaultPrevented).toBe(true);
        const zoomLevel = () => Number.parseFloat(
            screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent ?? '',
        );
        expect(zoomLevel()).toBeGreaterThan(100);

        fireEvent.wheel(viewport, {deltaY: 100, clientX: 400, ctrlKey: true});
        expect(zoomLevel()).toBe(100);

        expect(screen.getByRole('button', {name: 'Zoom in'})).toHaveProperty('disabled', false);
        expect(screen.getByRole('button', {name: 'Zoom out'})).toHaveProperty('disabled', true);
    });

    it('keeps an interval under the pointer through repeated zooms at different scroll positions', () => {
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
                toJSON: () => ({}),
            }),
        });
        Object.defineProperty(viewport, 'scrollWidth', {
            configurable: true,
            get: () => contentWidth(viewport),
        });

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        const executionTarget = container.querySelector<HTMLButtonElement>(
            'button[data-tooltip-phase="execution"]',
        )!;
        const targetCenter = () => {
            const left = Number.parseFloat(executionTarget.style.left);
            const width = Number.parseFloat(executionTarget.style.width);
            return left + width / 2 - viewport.scrollLeft;
        };
        const maxScroll = viewport.scrollWidth - viewport.clientWidth;
        const contentCenter = targetCenter() + viewport.scrollLeft;
        const minCursorX = Math.max(0, contentCenter - maxScroll);
        const maxCursorX = Math.min(viewport.clientWidth, contentCenter);
        const cursorPositions = [
            minCursorX + 20,
            (minCursorX + maxCursorX) / 2,
            maxCursorX - 20,
        ];

        for (const cursorX of cursorPositions) {
            viewport.scrollLeft = contentCenter - cursorX;
            fireEvent.scroll(viewport);
            expect(targetCenter()).toBeCloseTo(cursorX, 0);

            fireEvent.wheel(viewport, {deltaY: -100, clientX: 100 + cursorX, ctrlKey: true});
            expect(targetCenter()).toBeCloseTo(cursorX, 0);
            fireEvent.wheel(viewport, {deltaY: 100, clientX: 100 + cursorX, ctrlKey: true});
            expect(targetCenter()).toBeCloseTo(cursorX, 0);
        }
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
        expect(screen.getByRole('button', {name: 'Zoom in'})).toHaveProperty('disabled', true);

        for (let i = 0; i < 20; i += 1) {
            fireEvent.wheel(viewport, {deltaY: 200, clientX: 250, ctrlKey: true});
        }
        expect(contentWidth(viewport)).toBe(500);
        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('100%');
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
