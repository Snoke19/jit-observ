import {act, cleanup, fireEvent, render, screen, within} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import MethodTimeline from "@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx";

let viewportWidth = 1000;
const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');
const clientHeightDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientHeight');

class TestResizeObserver {
    static instances: TestResizeObserver[] = [];

    readonly observed: Element[] = [];
    readonly callback: ResizeObserverCallback;
    readonly disconnect = vi.fn();

    constructor(callback: ResizeObserverCallback) {
        this.callback = callback;
        TestResizeObserver.instances.push(this);
    }

    observe(target: Element) {
        this.observed.push(target);
    }

    unobserve() {
    }

    resize(width: number, height = 400) {
        const entry = {
            target: this.observed[0],
            contentRect: {width, height},
        } as ResizeObserverEntry;
        this.callback([entry], this as unknown as ResizeObserver);
    }
}

beforeEach(() => {
    viewportWidth = 1000;
    TestResizeObserver.instances = [];
    vi.stubGlobal('ResizeObserver', undefined);
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
        configurable: true,
        get() {
            return this.classList.contains('overflow-auto') ? viewportWidth : 0;
        },
    });
    Object.defineProperty(HTMLElement.prototype, 'clientHeight', {
        configurable: true,
        get() {
            return this.classList.contains('overflow-auto') ? 400 : 0;
        },
    });
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
    if (clientHeightDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientHeight', clientHeightDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientHeight?: number }).clientHeight;
    }
});

function makeEntry(overrides: Partial<CompilationTimelineEntry> = {}): CompilationTimelineEntry {
    return {
        compileId: '101',
        failureReason: null,
        failed: false,
        stale: false,
        emitted: true,
        compiler: 'C2',
        compilationKind: null,
        level: 'LEVEL_4',
        queuedSeconds: 95,
        compileStartSeconds: 96,
        methodEmitSeconds: 100,
        iicount: null,
        nativeSize: null,
        ...overrides,
    };
}

function viewport(): HTMLDivElement {
    const track = screen.getByRole('region', {name: 'Compilation timeline track'}) as HTMLDivElement;
    Object.defineProperty(track, 'scrollWidth', {
        configurable: true,
        get: () => contentWidth(track),
    });
    return track;
}

function contentWidth(track = viewport()): number {
    const width = Number.parseFloat((track.firstElementChild as HTMLElement).style.width);
    expect(Number.isFinite(width)).toBe(true);
    return width;
}

function phaseBars(phase: 'queue-wait' | 'execution'): HTMLElement[] {
    return [...viewport().querySelectorAll<HTMLElement>(`[data-phase="${phase}"]`)];
}

function phaseBar(phase: 'queue-wait' | 'execution', index: number = 0): HTMLElement {
    const bar = phaseBars(phase)[index];
    expect(bar).toBeDefined();
    return bar!;
}

function barLeft(bar: HTMLElement): number {
    return Number.parseFloat(bar.style.left);
}

function barWidth(bar: HTMLElement): number {
    return Number.parseFloat(bar.style.width);
}

function majorGridXs(): number[] {
    return [...viewport().querySelectorAll<HTMLElement>('*')]
        .filter(line => line.classList.contains('bg-border')
            || line.classList.contains('bg-border/40'))
        .map(line => Number.parseFloat(line.style.left))
        .filter(Number.isFinite);
}

function scaledX(seconds: number, domainMaxSeconds: number): number {
    return seconds / domainMaxSeconds * (contentWidth() - 24);
}

function attemptRow(compileId: string): HTMLElement {
    const label = within(screen.getByRole('list', {name: 'Compilation attempts'}))
        .getByText(`#${compileId}`);
    const row = label.closest<HTMLElement>('[role="listitem"]');
    expect(row).not.toBeNull();
    return row!;
}

function setViewportRect(left = 100) {
    Object.defineProperty(viewport(), 'getBoundingClientRect', {
        configurable: true,
        value: () => ({
            left,
            right: left + viewportWidth,
            top: 0,
            bottom: 400,
            width: viewportWidth,
            height: 400,
            x: left,
            y: 0,
            toJSON: () => ({}),
        }),
    });
}

function wheel(deltaY: number, cursorX: number, deltaMode: number = WheelEvent.DOM_DELTA_PIXEL): WheelEvent {
    const event = new WheelEvent('wheel', {
        deltaY,
        clientX: 100 + cursorX,
        ctrlKey: true,
        cancelable: true,
        bubbles: true,
    });
    if (event.deltaMode !== deltaMode) {
        Object.defineProperty(event, 'deltaMode', {configurable: true, value: deltaMode});
    }
    act(() => viewport().dispatchEvent(event));
    return event;
}

function taskStartX(): number {
    const queue = phaseBar('queue-wait');
    return barLeft(queue) + barWidth(queue);
}

function resizeViewport(width: number) {
    viewportWidth = width;
    act(() => {
        for (const observer of TestResizeObserver.instances) {
            if (observer.observed.includes(viewport())) observer.resize(width);
        }
    });
}

function observedViewport() {
    vi.stubGlobal('ResizeObserver', TestResizeObserver);
}

describe('MethodTimeline', () => {
    it('renders one centered empty state without the timeline panels when there are no entries', () => {
        render(<MethodTimeline entries={[]}/>);

        expect(screen.getAllByText('No compilation attempts were recorded.')).toHaveLength(1);
        expect(screen.queryByRole('list', {name: 'Compilation attempts'})).toBeNull();
        expect(screen.queryByRole('region', {name: 'Compilation timeline track'})).toBeNull();
    });

    it('keeps both timeline panels when entries exist', () => {
        render(<MethodTimeline entries={[makeEntry()]}/>);

        expect(screen.getByRole('list', {name: 'Compilation attempts'})).not.toBeNull();
        expect(screen.getByRole('region', {name: 'Compilation timeline track'})).not.toBeNull();
        expect(within(attemptRow('101')).getByText('Installed')).not.toBeNull();
    });

    it('prevents browser zoom on Ctrl+wheel while plain wheel remains native scrolling', () => {
        render(<MethodTimeline entries={[makeEntry()]}/>);
        const initialWidth = contentWidth();

        const plainWheel = new WheelEvent('wheel', {deltaY: -100, cancelable: true, bubbles: true});
        act(() => viewport().dispatchEvent(plainWheel));
        expect(plainWheel.defaultPrevented).toBe(false);
        expect(contentWidth()).toBe(initialWidth);

        const ctrlWheel = wheel(-100, 500);
        expect(ctrlWheel.defaultPrevented).toBe(true);
        expect(contentWidth()).toBeGreaterThan(initialWidth);
    });

    it('restores base scale and scroll position when Reset is clicked after zooming', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 1, methodEmitSeconds: 2})]}/>);

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        viewport().scrollLeft = 200;
        fireEvent.scroll(viewport());

        fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));
        expect(contentWidth()).toBe(viewportWidth);
        expect(viewport().scrollLeft).toBe(0);
        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('100%');
    });

    it('keeps failed outcomes distinct without drawing per-attempt vertical markers', () => {
        render(<MethodTimeline entries={[makeEntry({
            failed: true,
            queuedSeconds: 1,
            compileStartSeconds: 2,
            methodEmitSeconds: null,
        })]}/>);

        expect(phaseBar('queue-wait').className).toContain('bg-warning/45');
        expect(phaseBars('execution')).toHaveLength(0);
        expect(viewport().querySelector('[data-outcome="failed"]')).not.toBeNull();
        const startMarker = [...viewport().querySelectorAll<HTMLElement>('*')].find(element =>
            element.classList.contains('bg-chart-1/35') || element.classList.contains('bg-warning/35'));
        expect(startMarker).toBeUndefined();
    });

    it('represents failure with the row status and destructive indicator', () => {
        render(<MethodTimeline entries={[makeEntry({
            failed: true,
            queuedSeconds: 1,
            compileStartSeconds: 2,
            methodEmitSeconds: null,
        })]}/>);

        const row = attemptRow('101');
        const status = within(row).getByText('Failed');
        expect(status.className).toContain('text-destructive');
        expect(row.querySelector('i')?.className).toContain('bg-destructive');
    });

    it('preserves LogCompilation attempt order when timestamps are out of order', () => {
        render(<MethodTimeline entries={[
            makeEntry({compileId: '301', queuedSeconds: 50, compileStartSeconds: 51, methodEmitSeconds: 55}),
            makeEntry({compileId: '205', queuedSeconds: 10, compileStartSeconds: 11, methodEmitSeconds: 20}),
            makeEntry({compileId: null, queuedSeconds: null, compileStartSeconds: null, methodEmitSeconds: null}),
        ]}/>);

        const list = screen.getByRole('list', {name: 'Compilation attempts'});
        expect([...list.querySelectorAll<HTMLElement>('[role="listitem"]')]
            .map(row => row.querySelector('span')?.textContent?.trim()))
            .toEqual(['#301', '#205', '—']);
    });

    it('omits phases with missing endpoints and skips negative or non-finite timestamps', () => {
        render(<MethodTimeline entries={[
            makeEntry({compileId: '1', queuedSeconds: null, compileStartSeconds: null, methodEmitSeconds: 5}),
            makeEntry({compileId: '2', queuedSeconds: 8, compileStartSeconds: 9, methodEmitSeconds: null}),
            makeEntry({compileId: '3', queuedSeconds: -3, compileStartSeconds: 9, methodEmitSeconds: null}),
            makeEntry({
                compileId: '4',
                queuedSeconds: 1,
                compileStartSeconds: 2,
                methodEmitSeconds: Number.POSITIVE_INFINITY,
            }),
        ]}/>);

        expect(phaseBars('queue-wait')).toHaveLength(2);
        expect(phaseBars('execution')).toHaveLength(0);
        expect(viewport().innerHTML).not.toMatch(/NaN|Infinity/);
    });

    it('uses viewport width at 100% and enlarges the content only after zooming in', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 1, methodEmitSeconds: 2})]}/>);

        expect(contentWidth()).toBe(viewportWidth);
        expect(screen.getByRole('button', {name: 'Zoom out'})).toHaveProperty('disabled', true);
        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        expect(contentWidth()).toBeGreaterThan(viewportWidth);
    });

    it('renders a stale attempt with its distinct stale outcome', () => {
        render(<MethodTimeline entries={[makeEntry({
            compileId: '5',
            stale: true,
            failed: true,
            emitted: false,
            compiler: 'STALE_TASK',
            compilationKind: null,
            queuedSeconds: 5,
            compileStartSeconds: 6,
            methodEmitSeconds: null,
        })]}/>);

        expect(within(attemptRow('5')).getByText('Stale')).not.toBeNull();
        expect(within(attemptRow('5')).queryByText('Failed')).toBeNull();
        expect(viewport().querySelector('[data-outcome="stale"]')).not.toBeNull();
    });

    describe('horizontal coordinate system', () => {
        it('keeps the first and last compilation intervals inside the reachable range at high zoom', () => {
            render(<MethodTimeline entries={[
                makeEntry({compileId: 'a', queuedSeconds: 0, compileStartSeconds: 2, methodEmitSeconds: 4}),
                makeEntry({compileId: 'b', queuedSeconds: 6, compileStartSeconds: 8, methodEmitSeconds: 10}),
            ]}/>);
            const zoomIn = screen.getByRole('button', {name: 'Zoom in'});
            for (let index = 0; index < 4; index += 1) fireEvent.click(zoomIn);

            const track = viewport();
            track.scrollLeft = track.scrollWidth - track.clientWidth;
            fireEvent.scroll(track);
            const lastEnd = barLeft(phaseBar('execution', 1)) + barWidth(phaseBar('execution', 1));
            expect(lastEnd).toBeGreaterThanOrEqual(track.scrollLeft);
            expect(lastEnd).toBeLessThanOrEqual(track.scrollLeft + track.clientWidth);

            track.scrollLeft = 0;
            fireEvent.scroll(track);
            expect(barLeft(phaseBar('queue-wait', 0))).toBeGreaterThanOrEqual(0);
            expect(barLeft(phaseBar('queue-wait', 0))).toBeLessThanOrEqual(track.clientWidth);
        });

        it('updates ruler and interval positions together when timeline data changes in place', () => {
            const {rerender} = render(
                <MethodTimeline entries={[makeEntry({
                    compileId: 'a',
                    queuedSeconds: 0,
                    compileStartSeconds: 2,
                    methodEmitSeconds: 4
                })]}/>,
            );
            const startBefore = barLeft(phaseBar('execution'));

            rerender(
                <MethodTimeline entries={[makeEntry({
                    compileId: 'a',
                    queuedSeconds: 0,
                    compileStartSeconds: 4,
                    methodEmitSeconds: 10
                })]}/>,
            );

            const startAfter = barLeft(phaseBar('execution'));
            expect(startAfter).toBeLessThan(startBefore);
            expect(startAfter).toBeCloseTo(scaledX(4, 10), 6);
            expect(majorGridXs()).toContainEqual(expect.closeTo(scaledX(4, 10), 6));
            expect(barLeft(phaseBar('execution')) + barWidth(phaseBar('execution')))
                .toBeCloseTo(scaledX(10, 10), 6);
        });
    });

    describe('viewport resize observation', () => {
        function viewportObservers(): TestResizeObserver[] {
            const track = viewport();
            return TestResizeObserver.instances.filter(observer => observer.observed.includes(track));
        }

        it('observes the scroll viewport and disconnects its observer on unmount', () => {
            observedViewport();
            const {unmount} = render(<MethodTimeline entries={[makeEntry()]}/>);
            const observers = viewportObservers();

            expect(observers.length).toBeGreaterThanOrEqual(1);
            expect(observers.every(observer => observer.observed.includes(viewport()))).toBe(true);
            unmount();
            expect(observers.every(observer => observer.disconnect.mock.calls.length > 0)).toBe(true);
        });

        it('preserves zoom percentage and scroll position across a viewport resize', () => {
            observedViewport();
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 2, methodEmitSeconds: 10})]}/>);
            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            viewport().scrollLeft = 400;
            fireEvent.scroll(viewport());
            const zoomLabel = screen.getByRole('button', {name: 'Reset zoom to 100%'});
            const previousZoom = zoomLabel.textContent;

            resizeViewport(1308);

            expect(zoomLabel.textContent).toBe(previousZoom);
            expect(contentWidth()).toBeCloseTo(1308 * 1.5, 6);
            expect(viewport().scrollLeft).toBe(400);
        });
    });

    describe('zoom anchoring and wheel behavior', () => {
        const zoomEntries = [makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})];

        it('keeps the timestamp under the cursor anchored across Ctrl+wheel zoom', () => {
            render(<MethodTimeline entries={zoomEntries}/>);
            setViewportRect();
            const cursorX = taskStartX();

            wheel(-100, cursorX);
            expect(taskStartX() - viewport().scrollLeft).toBeCloseTo(cursorX, 5);

            wheel(100, cursorX);
            expect(taskStartX() - viewport().scrollLeft).toBeCloseTo(cursorX, 5);
            expect(contentWidth()).toBeCloseTo(viewportWidth, 6);
        });

        it('keeps repeated wheel zoom steps anchored without jumps', () => {
            render(<MethodTimeline entries={zoomEntries}/>);
            setViewportRect();
            const cursorX = taskStartX();
            let previousWidth = contentWidth();

            for (let index = 0; index < 4; index += 1) {
                wheel(-100, cursorX);
                expect(contentWidth()).toBeGreaterThan(previousWidth);
                expect(taskStartX() - viewport().scrollLeft).toBeCloseTo(cursorX, 5);
                previousWidth = contentWidth();
            }
        });

        it('uses the last cursor anchor when rapid wheel events batch together', () => {
            render(<MethodTimeline entries={zoomEntries}/>);
            setViewportRect();
            const cursorX = taskStartX();
            wheel(-100, cursorX);
            const oneStepWidth = contentWidth();

            act(() => {
                for (let index = 0; index < 3; index += 1) {
                    viewport().dispatchEvent(new WheelEvent('wheel', {
                        deltaY: -100,
                        clientX: 100 + cursorX,
                        ctrlKey: true,
                        cancelable: true,
                        bubbles: true,
                    }));
                }
            });

            expect(contentWidth()).toBeGreaterThan(oneStepWidth);
            expect(taskStartX() - viewport().scrollLeft).toBeCloseTo(cursorX, 5);
        });

        it('anchors zoom buttons at the center of the visible track', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5.12, methodEmitSeconds: 10})]}/>);
            const centerX = viewportWidth / 2;
            expect(taskStartX()).toBeCloseTo(centerX, 0);

            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            expect(taskStartX() - viewport().scrollLeft).toBeCloseTo(centerX, 0);

            fireEvent.click(screen.getByRole('button', {name: 'Zoom out'}));
            expect(taskStartX() - viewport().scrollLeft).toBeCloseTo(centerX, 0);
            expect(contentWidth()).toBeCloseTo(viewportWidth, 6);
        });

        it('keeps Reset disabled at base scale, where the track has no horizontal scroll range', () => {
            render(<MethodTimeline entries={zoomEntries}/>);

            expect(screen.getByRole('button', {name: 'Reset zoom to 100%'})).toHaveProperty('disabled', true);
            expect(contentWidth()).toBe(viewportWidth);
            expect(viewport().scrollWidth - viewport().clientWidth).toBe(0);
            expect(viewport().scrollLeft).toBe(0);
        });

        it('shows the live zoom level as a percentage label', () => {
            render(<MethodTimeline entries={zoomEntries}/>);
            const reset = screen.getByRole('button', {name: 'Reset zoom to 100%'});
            expect(reset.textContent).toBe('100%');

            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            expect(reset.textContent).toBe('150%');

            fireEvent.click(reset);
            expect(reset.textContent).toBe('100%');

            wheel(-100, 500);
            expect(reset.textContent).toBe('124.6%');
            fireEvent.click(reset);
            expect(reset.textContent).toBe('100%');
        });

        it('respects zoom limits and keeps displayed scale consistent with content width', () => {
            render(<MethodTimeline entries={zoomEntries}/>);
            const zoomIn = screen.getByRole('button', {name: 'Zoom in'}) as HTMLButtonElement;
            while (!zoomIn.disabled) fireEvent.click(zoomIn);

            expect(zoomIn.disabled).toBe(true);
            expect(contentWidth()).toBeLessThanOrEqual(16_000_000);
            expect(Number.parseFloat(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent!))
                .toBeCloseTo(contentWidth() / viewportWidth * 100, 0);

            const maxWidth = contentWidth();
            wheel(-100, 500);
            expect(contentWidth()).toBe(maxWidth);
        });

        it('normalizes line and page wheel deltas against pixel deltas', () => {
            render(<MethodTimeline entries={zoomEntries}/>);

            wheel(-48, 500);
            const pixelDeltaWidth = contentWidth();
            fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));

            wheel(-3, 500, WheelEvent.DOM_DELTA_LINE);
            expect(contentWidth()).toBeCloseTo(pixelDeltaWidth, 6);
            fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));

            wheel(-200, 500);
            const clampedWidth = contentWidth();
            fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));
            wheel(-0.5, 500, WheelEvent.DOM_DELTA_PAGE);
            expect(contentWidth()).toBeCloseTo(clampedWidth, 6);
            fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));
            wheel(-5000, 500);
            expect(contentWidth()).toBeCloseTo(clampedWidth, 6);
        });

        it('zooms continuously with wheel delta instead of fixed steps', () => {
            render(<MethodTimeline entries={zoomEntries}/>);

            wheel(-10, 500);
            const smallDeltaWidth = contentWidth();
            expect(smallDeltaWidth).toBeGreaterThan(viewportWidth);
            expect(smallDeltaWidth).toBeLessThan(viewportWidth * 1.25);

            fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));
            wheel(-100, 500);
            const notchWidth = contentWidth();
            expect(notchWidth).toBeGreaterThan(smallDeltaWidth);
            expect(notchWidth).toBeLessThan(viewportWidth * 1.25);

            fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));
            wheel(-5000, 500);
            expect(contentWidth()).toBeGreaterThan(notchWidth);
        });
    });

    describe('short intervals and accessible compilation details', () => {
        it('renders a minimum-width interval at its true start without changing its duration', () => {
            render(<MethodTimeline entries={[makeEntry({
                queuedSeconds: 10,
                compileStartSeconds: 10.001,
                methodEmitSeconds: 10.5,
            })]}/>);

            const queue = phaseBar('queue-wait');
            const contentRange = contentWidth() - 24;
            const trueStart = 10 / 10.5 * contentRange;
            const execution = phaseBar('execution');

            expect(barLeft(queue)).toBeCloseTo(trueStart, 6);
            expect(barWidth(queue)).toBe(2);
            expect(barWidth(execution)).toBeCloseTo((10.5 - 10.001) / 10.5 * contentRange, 6);
        });

        it('renders zero-duration intervals at their exact timestamp without invalid geometry', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 5, compileStartSeconds: 7, methodEmitSeconds: 7})]}/>);

            const execution = phaseBar('execution');
            expect(barLeft(execution)).toBe(contentWidth() - 24);
            expect(barWidth(execution)).toBe(2);
            expect(viewport().innerHTML).not.toMatch(/NaN|Infinity/);
        });
    });

    describe('attempt list placement', () => {
        it('keeps attempt labels outside the horizontal scroll viewport', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);

            const track = viewport();
            const list = screen.getByRole('list', {name: 'Compilation attempts'});
            const label = within(list).getByText('#101');
            expect(track.contains(label)).toBe(false);
            expect(list.contains(label)).toBe(true);
        });

        it('keeps attempt rows vertically aligned with the timeline while scrolling', () => {
            const entries = Array.from({length: 15}, (_, index) => makeEntry({
                compileId: String(100 + index),
                queuedSeconds: index,
                compileStartSeconds: index + 1,
                methodEmitSeconds: index + 2,
            }));
            render(<MethodTimeline entries={entries}/>);

            viewport().scrollTop = 88;
            fireEvent.scroll(viewport());

            const list = screen.getByRole('list', {name: 'Compilation attempts'});
            expect(list.style.transform).toBe('translateY(-88px)');
        });
    });
});
