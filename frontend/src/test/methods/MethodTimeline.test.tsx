import {act, cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';
import {TooltipProvider} from '@/components/ui/tooltip.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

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

function ruler(): HTMLDivElement {
    return screen.getByRole('group', {name: 'Elapsed log time ruler'}) as HTMLDivElement;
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

function majorLabels(): HTMLSpanElement[] {
    return [...ruler().querySelectorAll<HTMLSpanElement>('span')]
        .filter(label => label.parentElement?.style.left !== '');
}

function majorLabelX(label: HTMLSpanElement): number {
    return Number.parseFloat(label.parentElement!.style.left);
}

function secondsForLabel(label: HTMLSpanElement): number | null {
    const match = /^([\d,.]+)\s*(ms|s|min)$/.exec(label.textContent ?? '');
    if (!match) return null;
    const value = Number(match[1].replace(/,/g, ''));
    return match[2] === 'ms' ? value / 1000 : match[2] === 'min' ? value * 60 : value;
}

function majorGridXs(): number[] {
    return [...viewport().querySelectorAll<HTMLElement>('*')]
        .filter(line => line.classList.contains('bg-border')
            || line.classList.contains('bg-border/40'))
        .map(line => Number.parseFloat(line.style.left))
        .filter(Number.isFinite);
}

function majorTickXs(): number[] {
    return [...ruler().querySelectorAll<HTMLElement>('div')]
        .filter(tick => tick.classList.contains('h-2.5'))
        .map(tick => Number.parseFloat(tick.style.left))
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

function detailTarget(phase: 'queue-wait' | 'execution'): HTMLButtonElement {
    const target = viewport().querySelector<HTMLButtonElement>(`button[data-tooltip-phase="${phase}"]`);
    expect(target, `${phase} tooltip target`).not.toBeNull();
    return target!;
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

function labelViewportXs(): number[] {
    return majorLabels().map(majorLabelX).map(x => x - viewport().scrollLeft);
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

    it('uses ruler units that match the tick interval and adapts as zoom narrows the visible time', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 10, methodEmitSeconds: 20})]}/>);

        const labels = () => majorLabels().map(label => label.textContent ?? '');
        expect(labels().some(label => label.endsWith(' s'))).toBe(true);
        expect(labels().some(label => label.endsWith(' ms'))).toBe(false);

        const zoomIn = screen.getByRole('button', {name: 'Zoom in'}) as HTMLButtonElement;
        for (let index = 0; index < 3; index += 1) fireEvent.click(zoomIn);

        expect(labels().some(label => label.endsWith(' ms'))).toBe(true);
    });

    it('keeps ruler ticks populated and reasonably spaced after zooming and scrolling', async () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);
        const zoomIn = screen.getByRole('button', {name: 'Zoom in'});
        for (let index = 0; index < 6; index += 1) fireEvent.click(zoomIn);

        viewport().scrollLeft = 5000;
        fireEvent.scroll(viewport());
        await waitFor(() => expect(labelViewportXs().some(x => x >= 0 && x <= viewportWidth)).toBe(true));

        const xs = labelViewportXs();
        expect(xs.every(x => x >= -48 && x <= viewportWidth + 48)).toBe(true);
        const spacing = xs[1] - xs[0];
        expect(spacing).toBeGreaterThan(40);
        expect(spacing).toBeLessThan(250);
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

    it('keeps zero-time labels and queue intervals within the track origin', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 1, methodEmitSeconds: 2})]}/>);

        const zeroLabel = majorLabels().find(label => secondsForLabel(label) === 0);
        expect(zeroLabel).toBeDefined();
        expect(majorLabelX(zeroLabel!)).toBe(0);
        expect(barLeft(phaseBar('queue-wait'))).toBe(0);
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

    it('shows compilation identity and emission state in the interval tooltip', async () => {
        render(
            <TooltipProvider delay={0}>
                <MethodTimeline entries={[makeEntry({compileId: '77', nativeSize: 616000})]}/>
            </TooltipProvider>,
        );

        const target = detailTarget('execution');
        fireEvent.pointerEnter(target, {pointerType: 'mouse'});
        fireEvent.mouseEnter(target);

        const tooltip = await screen.findByText(/Compilation: 77/);
        expect(tooltip.textContent).toContain('Native method emitted: yes');
        expect(tooltip.textContent).toContain('Compiler: C2');
        // Native byte size is displayed in method details, not in this tooltip.
    });

    it('shows compilation timestamps, compiler, level, kind, and failure reason in the interval tooltip', async () => {
        render(
            <TooltipProvider delay={0}>
                <MethodTimeline entries={[makeEntry({
                    compileId: '42',
                    queuedSeconds: 95,
                    compileStartSeconds: 96,
                    methodEmitSeconds: null,
                    failed: true,
                    failureReason: 'unsupported layout',
                })]}/>
            </TooltipProvider>,
        );

        const target = detailTarget('queue-wait');
        expect(target.getAttribute('aria-label')).toContain('queue wait details');
        fireEvent.pointerEnter(target, {pointerType: 'mouse'});
        fireEvent.mouseEnter(target);

        const tooltip = await screen.findByText(/Compilation: 42/);
        expect(tooltip.textContent).toContain('Compiler: C2');
        expect(tooltip.textContent).toContain('Compilation level: LEVEL_4');
        expect(tooltip.textContent).toContain('Queued at: 95 s');
        expect(tooltip.textContent).toContain('Compile start: 96 s');
        expect(tooltip.textContent).toContain('Queue wait: 1 s');
        expect(tooltip.textContent).toContain('Failed: unsupported layout');
    });

    it('shows phase endpoints and actual duration in the interval tooltip', async () => {
        render(
            <TooltipProvider delay={0}>
                <MethodTimeline entries={[makeEntry({compileId: '9', queuedSeconds: 95, compileStartSeconds: 96})]}/>
            </TooltipProvider>,
        );

        const target = detailTarget('queue-wait');
        fireEvent.pointerEnter(target, {pointerType: 'mouse'});
        fireEvent.mouseEnter(target);
        const tooltip = await screen.findByText(/Compilation: 9/);

        expect(tooltip.textContent).toContain('Queued at: 95 s');
        expect(tooltip.textContent).toContain('Compile start: 96 s');
        expect(tooltip.textContent).toContain('Queue wait: 1 s');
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
        it('keeps ruler labels and grid lines in one shared coordinate space while scrolled', async () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);
            viewport().scrollLeft = 500;
            fireEvent.scroll(viewport());
            await waitFor(() => expect(majorLabels().length).toBeGreaterThanOrEqual(4));

            const gridXs = majorGridXs();
            expect(gridXs.length).toBeGreaterThanOrEqual(4);
            for (const label of majorLabels()) {
                expect(label.textContent).toMatch(/(?:ms|s|min)$/);
                expect(gridXs).toContainEqual(expect.closeTo(majorLabelX(label), 6));
            }
        });

        it('places queue and execution endpoints at the ruler positions for their timestamps', () => {
            render(<MethodTimeline entries={[
                makeEntry({compileId: 'a', queuedSeconds: 0, compileStartSeconds: 2, methodEmitSeconds: 4}),
                makeEntry({compileId: 'b', queuedSeconds: 6, compileStartSeconds: 8, methodEmitSeconds: 10}),
            ]}/>);

            const firstQueue = phaseBar('queue-wait', 0);
            const firstExecution = phaseBar('execution', 0);
            const secondQueue = phaseBar('queue-wait', 1);
            const secondExecution = phaseBar('execution', 1);

            const tickXs = majorTickXs();
            const gridXs = majorGridXs();
            for (const seconds of [0, 2, 4, 6, 8, 10]) {
                const x = scaledX(seconds, 10);
                expect(tickXs).toContainEqual(expect.closeTo(x, 6));
                expect(gridXs).toContainEqual(expect.closeTo(x, 6));
            }
            expect(barLeft(firstQueue)).toBeCloseTo(scaledX(0, 10), 6);
            expect(barLeft(firstQueue) + barWidth(firstQueue)).toBeCloseTo(scaledX(2, 10), 6);
            expect(barLeft(firstExecution)).toBeCloseTo(scaledX(2, 10), 6);
            expect(barLeft(firstExecution) + barWidth(firstExecution)).toBeCloseTo(scaledX(4, 10), 6);
            expect(barLeft(secondQueue)).toBeCloseTo(scaledX(6, 10), 6);
            expect(barLeft(secondQueue) + barWidth(secondQueue)).toBeCloseTo(scaledX(8, 10), 6);
            expect(barLeft(secondExecution) + barWidth(secondExecution)).toBeCloseTo(scaledX(10, 10), 6);
        });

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

        it('observes viewport size when the timeline mounts after an empty render', () => {
            observedViewport();
            const {rerender} = render(<MethodTimeline entries={[]}/>);
            rerender(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);

            resizeViewport(700);
            expect(contentWidth()).toBe(700);
            expect(Math.max(...labelViewportXs())).toBeLessThanOrEqual(700);

            resizeViewport(1308);
            expect(contentWidth()).toBe(1308);
            expect(Math.max(...labelViewportXs())).toBeGreaterThan(700);
        });

        it('recomputes visible ruler positions as the viewport gets wider and narrower', () => {
            observedViewport();
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);

            resizeViewport(700);
            const at700 = Math.max(...labelViewportXs());
            expect(at700).toBeLessThanOrEqual(700);

            resizeViewport(1308);
            const wider = Math.max(...labelViewportXs());
            expect(wider).toBeGreaterThan(at700);

            resizeViewport(500);
            expect(Math.max(...labelViewportXs())).toBeLessThan(wider);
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

        it('keeps ruler ticks, grid lines, and interval endpoints aligned after resize', () => {
            observedViewport();
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 2, methodEmitSeconds: 4})]}/>);
            resizeViewport(1308);

            for (const label of majorLabels()) {
                expect(majorGridXs()).toContainEqual(expect.closeTo(majorLabelX(label), 6));
            }
            expect(barLeft(phaseBar('queue-wait'))).toBeCloseTo(scaledX(0, 4), 6);
            expect(barLeft(phaseBar('queue-wait')) + barWidth(phaseBar('queue-wait')))
                .toBeCloseTo(scaledX(2, 4), 6);
            expect(barLeft(phaseBar('execution')) + barWidth(phaseBar('execution')))
                .toBeCloseTo(scaledX(4, 4), 6);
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

        it('provides a focusable hover target over short intervals without zooming on click', () => {
            render(<MethodTimeline entries={[makeEntry({
                queuedSeconds: 10,
                compileStartSeconds: 10.001,
                methodEmitSeconds: 10.5,
            })]}/>);

            const target = detailTarget('queue-wait');
            const bar = phaseBar('queue-wait');
            const left = Number.parseFloat(target.style.left);
            const width = Number.parseFloat(target.style.width);
            expect(target.getAttribute('aria-label')).toContain('queue wait details');
            expect(target.tabIndex).toBe(0);
            expect(width).toBeGreaterThanOrEqual(8);
            expect(left).toBeLessThanOrEqual(barLeft(bar));
            expect(left + width).toBeGreaterThanOrEqual(barLeft(bar) + barWidth(bar));

            const widthBefore = contentWidth();
            fireEvent.click(target);
            expect(contentWidth()).toBe(widthBefore);
        });

        it('shows actual short-interval endpoints and duration in its tooltip', async () => {
            render(
                <TooltipProvider delay={0}>
                    <MethodTimeline
                        entries={[makeEntry({compileId: '8', queuedSeconds: 10, compileStartSeconds: 10.001})]}/>
                </TooltipProvider>,
            );

            const target = detailTarget('queue-wait');
            fireEvent.pointerEnter(target, {pointerType: 'mouse'});
            fireEvent.mouseEnter(target);
            const tooltip = await screen.findByText(/Compilation: 8/);

            expect(tooltip.textContent).toContain('Queued at: 10 s');
            expect(tooltip.textContent).toContain('Compile start: 10.001 s');
            expect(tooltip.textContent).toContain('Queue wait: 1 ms');
        });

        /*
         * The previous SVG timeline made event markers clickable to focus a
         * timestamp and draw an active dot. The current HTML timeline treats
         * those lines as decoration; its accessible interval buttons are the
         * supported way to inspect attempts, and do not change zoom.
         */
        it('uses interval detail controls instead of marker-click focus', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);
            const target = detailTarget('execution');
            const initialWidth = contentWidth();

            fireEvent.click(target);
            expect(contentWidth()).toBe(initialWidth);
            expect(screen.getByRole('button', {name: 'Zoom in'})).toHaveProperty('disabled', false);
        });

        it('keeps queue and execution detail controls independent without moving the viewport', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);
            const queueTarget = detailTarget('queue-wait');
            const executionTarget = detailTarget('execution');

            fireEvent.click(queueTarget);
            fireEvent.click(executionTarget);
            expect(detailTarget('queue-wait')).toBe(queueTarget);
            expect(detailTarget('execution')).toBe(executionTarget);
            expect(viewport().scrollLeft).toBe(0);
            expect(contentWidth()).toBe(viewportWidth);
        });

        it('does not zoom when clicking outside an interval detail control', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);
            const track = viewport();
            const initialWidth = contentWidth();

            fireEvent.click(track);
            expect(contentWidth()).toBe(initialWidth);
            expect(detailTarget('execution')).toBeDefined();
        });

        it('makes interval detail controls keyboard focusable and inspectable', async () => {
            render(
                <TooltipProvider delay={0}>
                    <MethodTimeline
                        entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>
                </TooltipProvider>,
            );
            const target = detailTarget('execution');
            expect(target.getAttribute('aria-label')).toContain('execution details');
            target.focus();
            fireEvent.keyDown(target, {key: 'Enter'});

            expect(await screen.findByText(/Compilation: 101/)).not.toBeNull();
            expect(contentWidth()).toBe(viewportWidth);
        });

        it('keeps interval detail controls available through zooming and scrolling', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);
            const target = detailTarget('execution');

            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            viewport().scrollLeft = 200;
            fireEvent.scroll(viewport());

            expect(detailTarget('execution')).toBe(target);
        });

        it('updates detail controls when the represented attempt changes', () => {
            const {rerender} = render(<MethodTimeline entries={[makeEntry({compileId: '101'})]}/>);
            const oldTarget = detailTarget('queue-wait');
            expect(oldTarget.getAttribute('aria-label')).toContain('Compilation 101');

            rerender(<MethodTimeline entries={[makeEntry({compileId: '202'})]}/>);
            expect(screen.queryByRole('button', {name: /Compilation 101, queue wait details/})).toBeNull();
            expect(screen.getByRole('button', {name: /Compilation 202, queue wait details/})).not.toBeNull();
        });

        it('Reset restores base scale while keeping attempt inspection available', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);
            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            viewport().scrollLeft = 200;
            fireEvent.scroll(viewport());

            fireEvent.click(screen.getByRole('button', {name: 'Reset zoom to 100%'}));
            expect(contentWidth()).toBe(viewportWidth);
            expect(viewport().scrollLeft).toBe(0);
            expect(detailTarget('execution')).not.toBeNull();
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
