import {act, cleanup, fireEvent, render, screen, within} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';
import {TooltipProvider} from '@/components/ui/tooltip.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

afterEach(cleanup);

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

function plotArea(): SVGSVGElement {
    return screen.getByRole('group', {name: 'Compilation events by attempt'}) as unknown as SVGSVGElement;
}

function viewport(): HTMLDivElement {
    return document.querySelector('[data-slot="scroll-area-viewport"]') as HTMLDivElement;
}

/**
 * d3-axis renders each tick as a `<g class="tick" transform="translate(x,0)">`
 * wrapping the label text and tick line — the tick's x lives on the group's
 * transform, not on the text's x attribute.
 */
function tickXOfText(text: Element): number {
    const tickGroup = text.closest('g.tick');
    expect(tickGroup, `tick <g> of "${text.textContent}"`).not.toBeNull();
    const match = /translate\(([^,)]+)/.exec(tickGroup!.getAttribute('transform')!);
    expect(match, `transform of tick "${text.textContent}"`).not.toBeNull();
    return Number.parseFloat(match![1]);
}

describe('MethodTimeline', () => {
    it('renders one centered empty state without the timeline panels when there are no entries', () => {
        const {container} = render(<MethodTimeline entries={[]}/>);

        const message = screen.getByText('No compilation attempts were recorded.');
        expect(screen.getAllByText('No compilation attempts were recorded.')).toHaveLength(1);
        expect(message.className).toContain('w-full');
        expect(message.className).toContain('items-center');
        expect(message.className).toContain('justify-center');
        expect(container.querySelector('[data-slot="scroll-area-viewport"]')).toBeNull();
        expect(screen.queryByText('Tier')).toBeNull();
    });

    it('keeps both timeline panels when entries exist', () => {
        const {container} = render(<MethodTimeline entries={[makeEntry()]}/>);

        expect(screen.getByText('Tier')).not.toBeNull();
        expect(container.querySelectorAll('[data-attempt]')).toHaveLength(2);
    });

    it('initializes the axis in seconds rather than milliseconds for sub-10s timelines', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 1.2, compileStartSeconds: 1.5, methodEmitSeconds: 2.5})]}/>);

        const axis = screen.getByRole('img', {name: 'Elapsed log time axis'});
        const tickTexts = Array.from(axis.querySelectorAll('text')).map(node => node.textContent);

        expect(tickTexts.length).toBeGreaterThanOrEqual(5);
        expect(tickTexts.every(text => text?.endsWith(' s'))).toBe(true);
        expect(tickTexts.some(text => text?.endsWith(' ms'))).toBe(false);

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));

        const zoomedTickTexts = Array.from(axis.querySelectorAll('text')).map(node => node.textContent);
        expect(zoomedTickTexts.some(text => text?.endsWith(' ms'))).toBe(true);
    });

    it('keeps axis ticks populated and ~100px apart when zoomed in and scrolled', () => {
        render(<MethodTimeline entries={[makeEntry()]}/>);

        const zoomIn = screen.getByRole('button', {name: 'Zoom in'});
        for (let i = 0; i < 6; i += 1) {
            fireEvent.click(zoomIn); // 1.5^6 ≈ 11.39x zoom
        }

        const axis = screen.getByRole('img', {name: 'Elapsed log time axis'});
        const plotWidth = Number.parseFloat(axis.getAttribute('width')!);
        expect(plotWidth).toBeGreaterThan(10000);

        Object.defineProperty(viewport(), 'clientWidth', {configurable: true, value: 1308});
        viewport().scrollLeft = 5000;
        fireEvent.scroll(viewport());

        const tickLabels = within(axis).getAllByText(/ms|s|min/);
        expect(tickLabels.length).toBeGreaterThanOrEqual(5);

        const tickXs = tickLabels.map(node => tickXOfText(node));
        for (const tickX of tickXs) {
            expect(tickX).toBeGreaterThanOrEqual(5000);
            expect(tickX).toBeLessThanOrEqual(6308);
        }

        const spacing = tickXs[1] - tickXs[0];
        expect(spacing).toBeGreaterThan(40);
        expect(spacing).toBeLessThan(250);
    });

    it('prevents default browser zoom on Ctrl+wheel while zooming the plot', () => {
        render(<MethodTimeline entries={[makeEntry()]}/>);

        const plot = plotArea();
        const initialWidth = Number.parseFloat(plot.getAttribute('width')!);

        const plainWheel = new WheelEvent('wheel', {deltaY: -100, cancelable: true, bubbles: true});
        act(() => {
            plot.dispatchEvent(plainWheel);
        });
        expect(plainWheel.defaultPrevented).toBe(false);
        expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(initialWidth);

        const ctrlWheel = new WheelEvent('wheel', {deltaY: -100, ctrlKey: true, cancelable: true, bubbles: true});
        act(() => {
            plot.dispatchEvent(ctrlWheel);
        });
        expect(ctrlWheel.defaultPrevented).toBe(true);
        expect(Number.parseFloat(plot.getAttribute('width')!)).toBeGreaterThan(initialWidth);
    });

    it('offsets 0 s and t=0 markers from the left panel border so they are never clipped', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 1, methodEmitSeconds: 2})]}/>);

        const axis = screen.getByRole('img', {name: 'Elapsed log time axis'});
        const zeroTick = within(axis).getByText('0 s');
        expect(tickXOfText(zeroTick)).toBeGreaterThanOrEqual(16);

        const queuedCircle = plotArea().querySelector('circle[data-event="queued"]')!;
        expect(Number.parseFloat(queuedCircle.getAttribute('cx')!)).toBe(tickXOfText(zeroTick));
    });

    it('scrolls back to 0 when Reset is clicked after zooming', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 1, methodEmitSeconds: 2})]}/>);

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        viewport().scrollLeft = 300;
        fireEvent.scroll(viewport());

        fireEvent.click(screen.getByRole('button', {name: 'Reset'}));
        expect(viewport().scrollLeft).toBe(0);
        const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;
        expect(Number.parseFloat(axis.getAttribute('width')!)).toBe(1100);
    });

    it('keeps phase and marker colors independent of a failed outcome', () => {
        render(
            <MethodTimeline
                entries={[makeEntry({failed: true, queuedSeconds: 1, compileStartSeconds: 2, methodEmitSeconds: null})]}
            />,
        );

        const plot = plotArea();
        expect(plot.querySelector('rect[data-phase="queue-wait"]')!.classList.contains('fill-warning/45')).toBe(true);
        expect(plot.querySelector('rect[data-event="task-start"]')!.classList.contains('fill-chart-1')).toBe(true);
        expect(plot.querySelector('.fill-destructive')).toBeNull();
    });

    it('represents failure through the row status label and red indicator instead of lifecycle coloring', () => {
        render(
            <MethodTimeline
                entries={[makeEntry({failed: true, queuedSeconds: 1, compileStartSeconds: 2, methodEmitSeconds: null})]}
            />,
        );

        const label = document.querySelector('[data-attempt="101"]')!;
        expect(label.textContent).toContain('Failed');
        expect(label.querySelector('.bg-destructive')).not.toBeNull();
    });

    it('orders rows chronologically by queue/start timestamp, entries without timestamps last', () => {
        const {container} = render(
            <MethodTimeline
                entries={[
                    makeEntry({compileId: '301', queuedSeconds: 50, compileStartSeconds: 51, methodEmitSeconds: 55}),
                    makeEntry({compileId: '205', queuedSeconds: 10, compileStartSeconds: 11, methodEmitSeconds: 20}),
                    makeEntry({
                        compileId: null,
                        queuedSeconds: null,
                        compileStartSeconds: null,
                        methodEmitSeconds: null
                    }),
                ]}
            />,
        );

        const labels = Array.from(container.querySelectorAll('[data-attempt]'));
        expect(labels.map(label => label.textContent)).toEqual([
            expect.stringContaining('#205'),
            expect.stringContaining('#301'),
            expect.stringContaining('Attempt 3'),
        ]);
    });

    it('omits phases with missing endpoints and skips negative or non-finite timestamps', () => {
        render(
            <MethodTimeline
                entries={[
                    makeEntry({compileId: '1', queuedSeconds: null, compileStartSeconds: null, methodEmitSeconds: 5}),
                    makeEntry({compileId: '2', queuedSeconds: 8, compileStartSeconds: 9, methodEmitSeconds: null}),
                    makeEntry({compileId: '3', queuedSeconds: -3, compileStartSeconds: 9, methodEmitSeconds: null}),
                    makeEntry({
                        compileId: '4',
                        queuedSeconds: 1,
                        compileStartSeconds: 2,
                        methodEmitSeconds: Number.POSITIVE_INFINITY
                    }),
                ]}
            />,
        );

        const plot = plotArea();
        expect(plot.querySelectorAll('rect[data-phase="queue-wait"]').length).toBe(2); // entries 2 and 4
        expect(plot.querySelectorAll('rect[data-phase="execution"]').length).toBe(0);
        expect(plot.querySelectorAll('circle[data-event="emit"]').length).toBe(1); // entry 1 only
        expect(plot.querySelectorAll('circle[data-event="queued"]').length).toBe(2); // entries 2 and 4
        expect(plot.querySelectorAll('rect[data-event="task-start"]').length).toBe(3); // entries 2, 3, 4
    });

    it('keeps the time scale constant at the base plot width until the user zooms', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 1, methodEmitSeconds: 2})]}/>);

        const axis = screen.getByRole('img', {name: 'Elapsed log time axis'});
        Object.defineProperty(viewport(), 'clientWidth', {configurable: true, value: 700});
        viewport().scrollLeft = 100;
        fireEvent.scroll(viewport());
        expect(Number.parseFloat(axis.getAttribute('width')!)).toBe(1100);

        // zooming out is capped at the base scale — the axis can never shrink below it
        fireEvent.click(screen.getByRole('button', {name: 'Zoom out'}));
        expect(Number.parseFloat(axis.getAttribute('width')!)).toBe(1100);
        expect(screen.getByRole('button', {name: 'Zoom out'})).toHaveProperty('disabled', true);

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        expect(Number.parseFloat(axis.getAttribute('width')!)).toBeGreaterThan(1100);
    });

    it('shows native code size in the emit marker tooltip', async () => {
        render(
            <TooltipProvider delay={0}>
                <MethodTimeline entries={[makeEntry({compileId: '77', nativeSize: 616000})]}/>
            </TooltipProvider>,
        );

        const emitCircle = document.querySelector('circle[data-event="emit"]')!;
        fireEvent.pointerEnter(emitCircle, {pointerType: 'mouse'});
        fireEvent.mouseEnter(emitCircle);

        const popup = (await screen.findByText('602 KB')).closest('[data-slot="tooltip-content"]')!;
        expect(popup.textContent).toContain('nmethod installed');
        expect(popup.textContent).toContain('#77');
    });

    it('shows event type, timestamp and metadata in the marker tooltip', async () => {
        render(
            <TooltipProvider delay={0}>
                <MethodTimeline entries={[makeEntry({
                    compileId: '42',
                    queuedSeconds: 95,
                    compileStartSeconds: 96,
                    methodEmitSeconds: null,
                    failed: true,
                    failureReason: 'unsupported layout',
                    iicount: 1912,
                })]}/>
            </TooltipProvider>,
        );

        const queuedCircle = document.querySelector('circle[data-event="queued"]')!;
        fireEvent.pointerEnter(queuedCircle, {pointerType: 'mouse'});
        fireEvent.mouseEnter(queuedCircle);

        const popup = (await screen.findByText('95 s')).closest('[data-slot="tooltip-content"]')!;
        expect(popup.textContent).toContain('#42');
        expect(popup.textContent).toContain('C2');
        expect(popup.textContent).toContain('Level 4');
        expect(popup.textContent).toContain('1,912');
        expect(popup.textContent).toContain('unsupported layout');
    });

    it('shows phase name, endpoints and duration in the interval tooltip', async () => {
        render(
            <TooltipProvider delay={0}>
                <MethodTimeline entries={[makeEntry({compileId: '9', queuedSeconds: 95, compileStartSeconds: 96})]}/>
            </TooltipProvider>,
        );

        const segment = plotArea().querySelector('rect[data-interval-hit="queue-wait"]')!;
        fireEvent.pointerEnter(segment, {pointerType: 'mouse'});
        fireEvent.mouseEnter(segment);

        // "Queue wait" also appears in the legend — pick the text inside the tooltip popup.
        const matches = await screen.findAllByText('Queue wait');
        const popup = matches.map(node => node.closest('[data-slot="tooltip-content"]')).find(Boolean)!;
        expect(popup.textContent).toContain('95 s');
        expect(popup.textContent).toContain('96 s');
        expect(popup.textContent).toContain('1 s'); // duration 96 - 95
    });

    it('does not render two Stale badges when the compiler is STALE_TASK', () => {
        const {container} = render(
            <MethodTimeline
                entries={[makeEntry({
                    compileId: '5', stale: true, failed: true, emitted: false,
                    compiler: 'STALE_TASK', compilationKind: null,
                    queuedSeconds: 5, compileStartSeconds: 6, methodEmitSeconds: null
                })]}
            />,
        );

        expect(screen.getByText('Stale').textContent).toBe('Stale');
        expect(screen.queryByText('Failed')).toBeNull();
        expect(container.querySelector('[data-outcome="stale"]')).not.toBeNull();
    });

    describe('horizontal coordinate system', () => {
        /** x position of the axis tick labeled `text` (exact label match). */
        function tickX(axis: SVGSVGElement, text: string): number {
            const tick = [...axis.querySelectorAll('text')].find(t => t.textContent === text);
            expect(tick, `axis tick "${text}"`).toBeDefined();
            return tickXOfText(tick!);
        }

        function firstRowGridLineXs(plot: SVGSVGElement): number[] {
            return [...plot.querySelectorAll('line')]
                .filter(line => line.getAttribute('stroke-dasharray') === '2 4' && line.getAttribute('y1') === '0')
                .map(line => Number.parseFloat(line.getAttribute('x1')!));
        }

        it('renders axis labels, axis tick lines and plot grid lines in one shared coordinate space while scrolled', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);

            Object.defineProperty(viewport(), 'clientWidth', {configurable: true, value: 1308});
            viewport().scrollLeft = 500;
            fireEvent.scroll(viewport());

            const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;
            const plot = plotArea();
            const gridLineXs = firstRowGridLineXs(plot);

            const tickGroups = [...axis.querySelectorAll('g.tick')];
            expect(tickGroups.length).toBeGreaterThanOrEqual(4);
            for (const tickGroup of tickGroups) {
                // each tick wraps its own label and tick line at the group's x
                const label = tickGroup.querySelector('text')!;
                const tickLine = tickGroup.querySelector('line')!;
                expect(label.textContent).toBeTruthy();
                expect(label.textContent!.endsWith(' s')).toBe(true);
                expect(tickLine).not.toBeNull();
                // the plot's dashed grid line for the tick shares the axis tick's x
                const tickX = tickXOfText(label);
                expect(gridLineXs).toContainEqual(expect.closeTo(tickX, 6));
            }
        });

        it('places event markers and interval endpoints at the axis position of their own timestamps', () => {
            render(
                <MethodTimeline
                    entries={[
                        makeEntry({compileId: 'a', queuedSeconds: 0, compileStartSeconds: 2, methodEmitSeconds: 4}),
                        makeEntry({compileId: 'b', queuedSeconds: 6, compileStartSeconds: 8, methodEmitSeconds: 10}),
                    ]}
                />,
            );

            const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;
            const plot = plotArea();

            const x0 = tickX(axis, '0 s');
            const x2 = tickX(axis, '2 s');
            const x4 = tickX(axis, '4 s');
            const x10 = tickX(axis, '10 s');

            const [first, second] = [0, 1].map(row => ({
                queued: plot.querySelectorAll('circle[data-event="queued"]')[row]!,
                start: plot.querySelectorAll('rect[data-event="task-start"]')[row]!,
                emit: plot.querySelectorAll('circle[data-event="emit"]')[row]!,
                queueWait: plot.querySelectorAll('rect[data-phase="queue-wait"]')[row]!,
                execution: plot.querySelectorAll('rect[data-phase="execution"]')[row]!,
            }));

            // markers sit exactly where the axis draws their timestamp
            expect(Number.parseFloat(first.queued.getAttribute('cx')!)).toBeCloseTo(x0, 6);
            expect(Number.parseFloat(first.start.getAttribute('x')!) + 5).toBeCloseTo(x2, 6);
            expect(Number.parseFloat(first.emit.getAttribute('cx')!)).toBeCloseTo(x4, 6);
            expect(Number.parseFloat(second.queued.getAttribute('cx')!)).toBeCloseTo(tickX(axis, '6 s'), 6);
            expect(Number.parseFloat(second.emit.getAttribute('cx')!)).toBeCloseTo(x10, 6);

            // phase bars span exactly their tick positions
            expect(Number.parseFloat(first.queueWait.getAttribute('x')!)).toBeCloseTo(x0, 6);
            expect(Number.parseFloat(first.queueWait.getAttribute('x')!)
                + Number.parseFloat(first.queueWait.getAttribute('width')!)).toBeCloseTo(x2, 6);
            expect(Number.parseFloat(first.execution.getAttribute('x')!)).toBeCloseTo(x2, 6);
            expect(Number.parseFloat(first.execution.getAttribute('x')!)
                + Number.parseFloat(first.execution.getAttribute('width')!)).toBeCloseTo(x4, 6);
        });

        it('keeps the first and last events inside the reachable horizontal range at high zoom', () => {
            render(
                <MethodTimeline
                    entries={[
                        makeEntry({compileId: 'a', queuedSeconds: 0, compileStartSeconds: 2, methodEmitSeconds: 4}),
                        makeEntry({compileId: 'b', queuedSeconds: 6, compileStartSeconds: 8, methodEmitSeconds: 10}),
                    ]}
                />,
            );

            Object.defineProperty(viewport(), 'clientWidth', {configurable: true, value: 1308});
            const zoomIn = screen.getByRole('button', {name: 'Zoom in'});
            for (let i = 0; i < 4; i += 1) {
                fireEvent.click(zoomIn); // 1.5^4 ≈ 5.06x zoom
            }

            const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;
            const plot = plotArea();
            const plotWidth = Number.parseFloat(axis.getAttribute('width')!);
            const visiblePlotWidth = 1308; // the scroll viewport spans exactly the plot area
            // far right: the last emitted event is inside the visible window
            viewport().scrollLeft = plotWidth - 1308;
            fireEvent.scroll(viewport());
            const lastEmitCx = Number.parseFloat(
                [...plot.querySelectorAll('circle[data-event="emit"]')].at(-1)!.getAttribute('cx')!,
            );
            expect(lastEmitCx).toBeGreaterThanOrEqual(viewport().scrollLeft);
            expect(lastEmitCx).toBeLessThanOrEqual(viewport().scrollLeft + visiblePlotWidth);

            // far left: the first queued event is inside the visible window
            viewport().scrollLeft = 0;
            fireEvent.scroll(viewport());
            const firstQueuedCx = Number.parseFloat(
                plot.querySelector('circle[data-event="queued"]')!.getAttribute('cx')!,
            );
            expect(firstQueuedCx).toBeGreaterThanOrEqual(0);
            expect(firstQueuedCx).toBeLessThanOrEqual(visiblePlotWidth);
        });

        it('updates the axis, grid lines and markers together when the timeline data changes in place', () => {
            const {rerender} = render(
                <MethodTimeline
                    entries={[makeEntry({
                        compileId: 'a',
                        queuedSeconds: 0,
                        compileStartSeconds: 2,
                        methodEmitSeconds: 4
                    })]}
                />,
            );
            const startCenterBefore = Number.parseFloat(
                plotArea().querySelector('rect[data-event="task-start"]')!.getAttribute('x')!,
            ) + 5;

            // same attempt, now spanning a range two and a half times as long
            rerender(
                <MethodTimeline
                    entries={[makeEntry({
                        compileId: 'a',
                        queuedSeconds: 0,
                        compileStartSeconds: 4,
                        methodEmitSeconds: 10
                    })]}
                />,
            );

            const plot = plotArea();
            const startCenter = Number.parseFloat(
                plot.querySelector('rect[data-event="task-start"]')!.getAttribute('x')!,
            ) + 5;
            // 4 s of a 10.2 s range sits left of 2 s of a 4.08 s range: the scale stretched
            expect(startCenter).toBeLessThan(startCenterBefore);

            // ...and the moved marker still lands exactly on the axis tick and grid line for its own timestamp
            const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;
            const startTickX = tickX(axis, '4 s');
            expect(startCenter).toBeCloseTo(startTickX, 6);
            expect(firstRowGridLineXs(plot)).toContainEqual(expect.closeTo(startTickX, 6));

            // the range-boundary marker lands on its tick the same way
            const emitCx = Number.parseFloat(plot.querySelector('circle[data-event="emit"]')!.getAttribute('cx')!);
            expect(emitCx).toBeCloseTo(tickX(axis, '10 s'), 6);
        });
    });

    describe('viewport resize observation', () => {
        class MockResizeObserver {
            static instances: MockResizeObserver[] = [];

            readonly observed: Element[] = [];
            readonly observe = vi.fn((target: Element) => {
                this.observed.push(target);
            });
            readonly unobserve = vi.fn();
            readonly disconnect = vi.fn();
            readonly callback: ResizeObserverCallback;

            constructor(callback: ResizeObserverCallback) {
                this.callback = callback;
                MockResizeObserver.instances.push(this);
            }

            /** Simulate the browser notifying this observer of a size change. */
            emit() {
                this.callback([], this as unknown as ResizeObserver);
            }
        }

        beforeEach(() => {
            MockResizeObserver.instances = [];
            vi.stubGlobal('ResizeObserver', MockResizeObserver);
        });

        afterEach(() => {
            vi.unstubAllGlobals();
        });

        /** Base UI's ScrollAreaViewport also observes the viewport with its own ResizeObserver. */
        function viewportResizeObservers(): MockResizeObserver[] {
            const target = viewport();
            return MockResizeObserver.instances.filter(observer => observer.observed.includes(target));
        }

        /** A real resize notifies every observer watching the viewport, so emit on all of them. */
        function emitViewportResize() {
            act(() => {
                for (const observer of viewportResizeObservers()) observer.emit();
            });
        }

        function setViewportWidth(width: number) {
            Object.defineProperty(viewport(), 'clientWidth', {configurable: true, value: width});
        }

        function tickLabelXs(axis: SVGSVGElement): number[] {
            return [...axis.querySelectorAll('text')].map(t => tickXOfText(t));
        }

        it('observes the scroll viewport and disconnects its observer on unmount', () => {
            const {unmount} = render(<MethodTimeline entries={[makeEntry()]}/>);

            const observers = viewportResizeObservers();
            expect(observers.length).toBeGreaterThanOrEqual(1);
            for (const observer of observers) {
                expect(observer.observe).toHaveBeenCalledWith(viewport());
            }

            unmount();
            for (const observer of observers) {
                expect(observer.disconnect).toHaveBeenCalled();
            }
        });

        it('recomputes the visible range on resize when the plot mounts after an empty render', () => {
            // with no entries there is no scroll viewport at all; the observer
            // must attach when it appears, or later resizes go undetected
            const {rerender} = render(<MethodTimeline entries={[]}/>);
            rerender(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);

            const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;

            setViewportWidth(700);
            emitViewportResize();
            const at700 = Math.max(...tickLabelXs(axis));
            expect(at700).toBeLessThanOrEqual(700); // the resize was picked up by the component's own observer

            setViewportWidth(1308);
            emitViewportResize();
            expect(Math.max(...tickLabelXs(axis))).toBeGreaterThan(at700);
        });

        it('recomputes the visible time range when the viewport is resized wider and narrower', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);

            const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;

            setViewportWidth(700);
            emitViewportResize();
            const at700 = Math.max(...tickLabelXs(axis));
            expect(at700).toBeLessThanOrEqual(700); // ticks stop at the visible right edge

            setViewportWidth(1308);
            emitViewportResize();
            const wider = Math.max(...tickLabelXs(axis));
            expect(wider).toBeGreaterThan(at700); // the wider window reaches further along the time axis

            setViewportWidth(500);
            emitViewportResize();
            expect(Math.max(...tickLabelXs(axis))).toBeLessThan(wider);
        });

        it('preserves scroll position and zoom across a resize', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 2, methodEmitSeconds: 10})]}/>);

            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            const plot = plotArea();
            const zoomedWidth = Number.parseFloat(plot.getAttribute('width')!);
            expect(zoomedWidth).toBeGreaterThan(1100);

            setViewportWidth(1308);
            viewport().scrollLeft = 400;
            fireEvent.scroll(viewport());

            emitViewportResize();

            expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(zoomedWidth); // zoom untouched
            expect(viewport().scrollLeft).toBe(400); // no reset, no horizontal jump
        });

        it('keeps axis ticks, grid lines and event markers aligned after a resize', () => {
            render(
                <MethodTimeline
                    entries={[makeEntry({
                        compileId: 'a',
                        queuedSeconds: 0,
                        compileStartSeconds: 2,
                        methodEmitSeconds: 4
                    })]}
                />,
            );
            setViewportWidth(1308);
            emitViewportResize();

            const axis = screen.getByRole('img', {name: 'Elapsed log time axis'}) as unknown as SVGSVGElement;
            const plot = plotArea();
            const gridLineXs = [...plot.querySelectorAll('line')]
                .filter(line => line.getAttribute('stroke-dasharray') === '2 4' && line.getAttribute('y1') === '0')
                .map(line => Number.parseFloat(line.getAttribute('x1')!));

            const labelXs = tickLabelXs(axis);
            expect(labelXs.length).toBeGreaterThanOrEqual(3);
            for (const labelX of labelXs) {
                expect(gridLineXs).toContainEqual(expect.closeTo(labelX, 6));
            }

            const tickX = (text: string) => tickXOfText(
                [...axis.querySelectorAll('text')].find(t => t.textContent === text)!,
            );
            expect(Number.parseFloat(plot.querySelector('circle[data-event="queued"]')!.getAttribute('cx')!))
                .toBeCloseTo(tickX('0 s'), 6);
            expect(Number.parseFloat([...plot.querySelectorAll('circle[data-event="emit"]')].at(-1)!.getAttribute('cx')!))
                .toBeCloseTo(tickX('4 s'), 6);
        });
    });

    describe('zoom anchoring and wheel behavior', () => {
        const ZOOM_ENTRIES = [makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})];

        function setClientWidth(width: number) {
            Object.defineProperty(viewport(), 'clientWidth', {configurable: true, value: width});
        }

        /** Center x of the 5 s task-start diamond, in plot-local coordinates. */
        function taskStartCenterX(): number {
            const rect = plotArea().querySelector('rect[data-event="task-start"]')!;
            return Number.parseFloat(rect.getAttribute('x')!) + Number.parseFloat(rect.getAttribute('width')!) / 2;
        }

        function wheelEvent(deltaY: number, clientX: number, deltaMode = 0): WheelEvent {
            const event = new WheelEvent('wheel', {deltaY, clientX, ctrlKey: true, cancelable: true, bubbles: true});
            if (event.deltaMode !== deltaMode) {
                Object.defineProperty(event, 'deltaMode', {configurable: true, value: deltaMode});
            }
            return event;
        }

        function wheel(plot: SVGSVGElement, deltaY: number, clientX: number, deltaMode = 0) {
            act(() => {
                plot.dispatchEvent(wheelEvent(deltaY, clientX, deltaMode));
            });
        }

        function resetToBaseScale(plot: SVGSVGElement) {
            fireEvent.click(screen.getByRole('button', {name: 'Reset'}));
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(1100);
        }

        it('keeps the timestamp under the cursor anchored across ctrl+wheel zoom', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            setClientWidth(1308);
            const plot = plotArea();

            // park the cursor exactly on the 5 s task-start marker
            const cursorX = taskStartCenterX() - viewport().scrollLeft;
            expect(cursorX).toBeGreaterThan(0);

            wheel(plot, -100, cursorX); // zoom in
            expect(taskStartCenterX() - viewport().scrollLeft).toBeCloseTo(cursorX, 6);

            wheel(plot, 100, cursorX); // zoom out
            expect(taskStartCenterX() - viewport().scrollLeft).toBeCloseTo(cursorX, 6);
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBeCloseTo(1100, 6); // back to the base scale
        });

        it('keeps repeated wheel zoom steps anchored without jumps', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            setClientWidth(1308);
            const plot = plotArea();

            const cursorX = taskStartCenterX() - viewport().scrollLeft;
            let previousWidth = Number.parseFloat(plot.getAttribute('width')!);
            let previousScrollLeft = viewport().scrollLeft;

            for (let step = 0; step < 4; step += 1) {
                wheel(plot, -100, cursorX);
                const width = Number.parseFloat(plot.getAttribute('width')!);
                expect(width).toBeGreaterThan(previousWidth); // smooth growth, no discontinuity between steps
                expect(viewport().scrollLeft).toBeGreaterThan(previousScrollLeft);
                // the 5 s timestamp stays under the cursor after every step
                expect(taskStartCenterX() - viewport().scrollLeft).toBeCloseTo(cursorX, 6);
                previousWidth = width;
                previousScrollLeft = viewport().scrollLeft;
            }
        });

        it('applies rapid wheel events as one stable commit at the final cursor position', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            setClientWidth(1308);
            const plot = plotArea();

            const cursorX = taskStartCenterX() - viewport().scrollLeft;

            wheel(plot, -100, cursorX);
            const oneStepWidth = Number.parseFloat(plot.getAttribute('width')!);
            expect(taskStartCenterX() - viewport().scrollLeft).toBeCloseTo(cursorX, 6);

            // three more events before React commits — the last anchor must win without a jump
            act(() => {
                for (let i = 0; i < 3; i += 1) {
                    plot.dispatchEvent(wheelEvent(-100, cursorX));
                }
            });

            expect(Number.parseFloat(plot.getAttribute('width')!)).toBeGreaterThan(oneStepWidth);
            expect(taskStartCenterX() - viewport().scrollLeft).toBeCloseTo(cursorX, 6);
        });

        it('anchors the zoom buttons at the center of the visible plot area', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            setClientWidth(1308);
            const plot = plotArea();
            const centerViewportX = 1308 / 2;
            // the 10 s emit marker sits far enough right of the center to be parkable there
            const emitCenterX = () => Number.parseFloat(
                plotArea().querySelector('circle[data-event="emit"]')!.getAttribute('cx')!,
            );

            // park the 10 s marker exactly at the center of the visible plot
            viewport().scrollLeft = emitCenterX() - centerViewportX;
            fireEvent.scroll(viewport());

            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            expect(emitCenterX() - viewport().scrollLeft).toBeCloseTo(centerViewportX, 6);

            fireEvent.click(screen.getByRole('button', {name: 'Zoom out'}));
            expect(emitCenterX() - viewport().scrollLeft).toBeCloseTo(centerViewportX, 6);
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBeCloseTo(1100, 6);
        });

        it('Reset at the base zoom only clears the scroll position', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            setClientWidth(1024);
            viewport().scrollLeft = 300; // 1324 px of content − 1024 px viewport
            fireEvent.scroll(viewport());

            fireEvent.click(screen.getByRole('button', {name: 'Reset'}));
            expect(viewport().scrollLeft).toBe(0);
            expect(Number.parseFloat(plotArea().getAttribute('width')!)).toBe(1100);
        });

        it('shows the live zoom level as a percentage label', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            const label = screen.getByTitle('Zoom level');
            expect(label.textContent).toBe('100%');

            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            expect(label.textContent).toBe('150%');

            fireEvent.click(screen.getByRole('button', {name: 'Reset'}));
            expect(label.textContent).toBe('100%');

            wheel(plotArea(), -100, 500); // exp factor 1.246 → 124.6% → shown as 125%
            expect(label.textContent).toBe('125%');

            fireEvent.click(screen.getByRole('button', {name: 'Reset'}));
            expect(label.textContent).toBe('100%');
        });

        it('keeps wheel zoom within the existing MIN_ZOOM and MAX_ZOOM bounds', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            const plot = plotArea();

            // at MIN_ZOOM a zoom-out wheel is a complete no-op — no geometry change at all
            wheel(plot, 100, 500);
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(1100);
            expect(viewport().scrollLeft).toBe(0);

            // a ctrl+wheel with zero deltaY (horizontal scroll) must not zoom either
            wheel(plot, 0, 500);
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(1100);

            const zoomIn = screen.getByRole('button', {name: 'Zoom in'});
            for (let i = 0; i < 18; i += 1) {
                fireEvent.click(zoomIn); // 1.5^18 exceeds MAX_ZOOM → clamped
            }
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(1100 * 1000);
            expect(screen.getByTitle('Zoom level').textContent).toBe('100,000%');

            wheel(plot, -100, 500);
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(1100 * 1000); // clamped at MAX_ZOOM
        });

        it('normalizes line and page wheel deltas against pixel deltas', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            const plot = plotArea();
            const width = () => Number.parseFloat(plot.getAttribute('width')!);

            wheel(plot, -48, 500); // pixels (deltaMode 0)
            const pixel48 = width();
            resetToBaseScale(plot);

            wheel(plot, -3, 500, 1); // 3 lines ≡ 48 px
            expect(width()).toBeCloseTo(pixel48, 6);
            resetToBaseScale(plot);

            wheel(plot, -200, 500); // pixel clamp boundary
            const clamped = width();
            resetToBaseScale(plot);

            wheel(plot, -0.5, 500, 2); // half a page ≡ 200 px, also at the clamp
            expect(width()).toBeCloseTo(clamped, 6);
            resetToBaseScale(plot);

            wheel(plot, -5000, 500); // momentum spike clamps to the same factor
            expect(width()).toBeCloseTo(clamped, 6);
        });

        it('zooms continuously with the wheel delta instead of fixed steps', () => {
            render(<MethodTimeline entries={ZOOM_ENTRIES}/>);
            const plot = plotArea();
            const width = () => Number.parseFloat(plot.getAttribute('width')!);

            wheel(plot, -10, 500);
            const small = width();
            expect(small).toBeGreaterThan(1100);
            expect(small).toBeLessThan(1100 * 1.25); // finer than the old fixed 1.25 step

            resetToBaseScale(plot);
            wheel(plot, -100, 500);
            const notch = width();
            expect(notch).toBeGreaterThan(small);
            expect(notch).toBeLessThan(1100 * 1.25); // a full notch stays just under the old fixed step

            resetToBaseScale(plot);
            wheel(plot, -5000, 500);
            expect(width()).toBeGreaterThan(notch); // a clamped momentum spike zooms further than one notch
        });
    });

    describe('short intervals, marker focus and active dot', () => {
        /**
         * Plot-local x position of a timestamp at the current zoom, mirroring
         * the component's scale: 20 px left padding, `timeEnd = max * 1.02`.
         */
        function xOf(time: number, timeEnd: number, plotWidth: number): number {
            return 20 + (time / timeEnd) * (plotWidth - 20);
        }

        /** The invisible per-interval hover target (tooltip only, never clickable). */
        function hitRect(phase: 'queue-wait' | 'execution'): SVGSVGElement {
            return plotArea().querySelector(`rect[data-interval-hit="${phase}"]`) as SVGSVGElement;
        }

        function marker(event: 'queued' | 'task-start' | 'emit'): Element {
            return plotArea().querySelector(`[data-event="${event}"]`)!;
        }

        function activeDot(event: 'queued' | 'task-start' | 'emit'): Element | null {
            return plotArea().querySelector(`[data-active-dot="${event}"]`);
        }

        function setClientWidth(width: number) {
            Object.defineProperty(viewport(), 'clientWidth', {configurable: true, value: width});
        }

        it('renders a compact tick at the true location instead of a stretched bar for subpixel intervals', () => {
            // queue wait 1 ms over a 10.71 s range is ~0.1 px true width
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 10, compileStartSeconds: 10.001, methodEmitSeconds: 10.5})]}/>);

            const plot = plotArea();
            const timeEnd = 10.5 * 1.02;
            const basePlotWidth = 1100;
            const tick = plot.querySelector('rect[data-phase="queue-wait"]')!;

            // the visible element is the compact tick, not a minimum-width bar
            expect(tick.getAttribute('data-short-interval')).toBe('true');
            expect(plot.querySelector('rect[data-phase="queue-wait"]:not([data-short-interval])')).toBeNull();
            expect(tick.getAttribute('width')).toBe('2');
            expect(tick.getAttribute('height')).toBe('14');

            // the tick is centered on the interval's true geometric location
            const tickCenter = Number.parseFloat(tick.getAttribute('x')!)
                + Number.parseFloat(tick.getAttribute('width')!) / 2;
            const trueCenter = (xOf(10, timeEnd, basePlotWidth) + xOf(10.001, timeEnd, basePlotWidth)) / 2;
            expect(tickCenter).toBeCloseTo(trueCenter, 6);

            // an interval wide enough to read still renders as a true-width bar
            const execution = plot.querySelector('rect[data-phase="execution"]')!;
            expect(execution.getAttribute('data-short-interval')).toBeNull();
            expect(Number.parseFloat(execution.getAttribute('width')!))
                .toBeCloseTo(xOf(10.5, timeEnd, basePlotWidth) - xOf(10.001, timeEnd, basePlotWidth), 6);
        });

        it('renders zero-duration intervals as ticks at the exact position without invalid geometry', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 5, compileStartSeconds: 7, methodEmitSeconds: 7})]}/>);

            const executionTick = plotArea().querySelector('rect[data-phase="execution"]')!;
            expect(executionTick.getAttribute('data-short-interval')).toBe('true');
            const tickCenter = Number.parseFloat(executionTick.getAttribute('x')!)
                + Number.parseFloat(executionTick.getAttribute('width')!) / 2;
            expect(tickCenter).not.toBeNaN();
            expect(tickCenter).toBeCloseTo(xOf(7, 7 * 1.02, 1100), 6);
        });

        it('gives short intervals a hover-only hit area that is not clickable', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 10, compileStartSeconds: 10.001, methodEmitSeconds: 10.5})]}/>);

            const hit = hitRect('queue-wait');
            expect(hit.getAttribute('width')).toBe('16');
            expect(hit.getAttribute('height')).toBe('24');
            expect(hit.getAttribute('role')).toBeNull(); // not a button
            expect(hit.getAttribute('tabindex')).toBeNull(); // not focusable
            expect(hit.getAttribute('aria-pressed')).toBeNull();

            // the hover target covers the compact tick
            const tick = plotArea().querySelector('rect[data-phase="queue-wait"]')!;
            const tickX = Number.parseFloat(tick.getAttribute('x')!);
            const hitX = Number.parseFloat(hit.getAttribute('x')!);
            expect(hitX).toBeLessThanOrEqual(tickX);
            expect(hitX + 16).toBeGreaterThanOrEqual(tickX + 2);

            // clicking the line does nothing: no zoom, no active dot anywhere
            const widthBefore = plotArea().getAttribute('width');
            fireEvent.click(hit);
            expect(plotArea().getAttribute('width')).toBe(widthBefore);
            expect(plotArea().querySelector('[data-active-dot]')).toBeNull();
        });

        it('keeps exact endpoints and duration in the short-interval tooltip', async () => {
            render(
                <TooltipProvider delay={0}>
                    <MethodTimeline
                        entries={[makeEntry({compileId: '8', queuedSeconds: 10, compileStartSeconds: 10.001})]}/>
                </TooltipProvider>,
            );

            const hit = hitRect('queue-wait');
            fireEvent.pointerEnter(hit, {pointerType: 'mouse'});
            fireEvent.mouseEnter(hit);

            // "Queue wait" also appears in the legend - pick the text inside the tooltip popup.
            const matches = await screen.findAllByText('Queue wait');
            const popup = matches.map(node => node.closest<HTMLElement>('[data-slot="tooltip-content"]'))
                .find(Boolean)!;
            expect(within(popup).getByText('10 s')).toBeDefined(); // start
            expect(within(popup).getByText('10.001 s')).toBeDefined(); // end
            expect(within(popup).getByText('0.001 s')).toBeDefined(); // duration, not falsified
        });

        it('clicking a marker centers it at a moderate focus zoom and marks it active', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>); // emit at 100 s over timeEnd 102 s
            setClientWidth(1308);

            const plot = plotArea();
            fireEvent.click(marker('emit') as SVGSVGElement);

            // the focused window is 5% of the whole range -> constant ~20x zoom:
            // bars are clearly visible but NOT stretched to screen-length
            const timeEnd = 100 * 1.02;
            const expectedZoom = 1308 / ((timeEnd * 0.05) * ((1100 - 20) / timeEnd));
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBeCloseTo(1100 * expectedZoom, 6);
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBeLessThan(1100 * 1000); // below MAX_ZOOM
            expect(screen.getByTitle('Zoom level').textContent).toBe('2,420%');

            const emitCx = Number.parseFloat(marker('emit').getAttribute('cx')!);
            expect(emitCx - viewport().scrollLeft).toBeCloseTo(1308 / 2, 6);

            // the clicked dot is the active one: ring + aria-pressed
            expect(activeDot('emit')).not.toBeNull();
            expect(marker('emit').getAttribute('aria-pressed')).toBe('true');
            expect(activeDot('queued')).toBeNull();
        });

        it('re-centers a second clicked marker at the same focus zoom and moves the active dot', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);
            setClientWidth(1308);

            const plot = plotArea();
            // markers at the timeline edges clamp instead of centering; 5 s is mid-range
            fireEvent.click(marker('task-start') as SVGSVGElement);
            const widthAfterFirst = Number.parseFloat(plot.getAttribute('width')!);
            expect(Number.parseFloat(marker('task-start').getAttribute('x')!)
                + 5 - viewport().scrollLeft).toBeCloseTo(1308 / 2, 6);
            expect(activeDot('task-start')).not.toBeNull();

            // same target zoom this time: no geometry change, only the scroll moves to the emit marker
            fireEvent.click(marker('emit') as SVGSVGElement);
            expect(Number.parseFloat(plot.getAttribute('width')!)).toBe(widthAfterFirst);
            expect(Number.parseFloat(marker('emit').getAttribute('cx')!)
                - viewport().scrollLeft).toBeCloseTo(1308 / 2, 6);
            expect(activeDot('emit')).not.toBeNull();
            expect(activeDot('task-start')).toBeNull();
        });

        it('clicking anywhere outside the dots resets the active dot without zooming', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);
            setClientWidth(1308);

            const plot = plotArea();
            fireEvent.click(marker('emit') as SVGSVGElement);
            const widthAfterFocus = plot.getAttribute('width');
            expect(activeDot('emit')).not.toBeNull();

            // click a line (the queue-wait hover strip): bubbles past the dots -> resets, no zoom change
            fireEvent.click(hitRect('queue-wait'));
            expect(activeDot('emit')).toBeNull();
            expect(marker('emit').getAttribute('aria-pressed')).toBe('false');
            expect(plot.getAttribute('width')).toBe(widthAfterFocus);

            // re-activate, then a click on the empty plot background also resets
            fireEvent.click(marker('emit') as SVGSVGElement);
            expect(activeDot('emit')).not.toBeNull();
            fireEvent.click(plot);
            expect(activeDot('emit')).toBeNull();
            expect(plot.getAttribute('width')).toBe(widthAfterFocus);
        });

        it('activates and focuses a marker with Enter and Space on keyboard focus', () => {
            render(<MethodTimeline
                entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 5, methodEmitSeconds: 10})]}/>);
            setClientWidth(1308);

            const taskStart = marker('task-start');
            expect(taskStart.getAttribute('role')).toBe('button');
            expect(taskStart.getAttribute('tabindex')).toBe('0');
            expect(taskStart.getAttribute('aria-pressed')).toBe('false');

            const widthBefore = Number.parseFloat(plotArea().getAttribute('width')!);
            fireEvent.keyDown(taskStart, {key: 'Enter'});
            expect(taskStart.getAttribute('aria-pressed')).toBe('true');
            expect(activeDot('task-start')).not.toBeNull();
            expect(Number.parseFloat(plotArea().getAttribute('width')!)).toBeGreaterThan(widthBefore);

            fireEvent.keyDown(taskStart, {key: ' '}); // stays active, re-centers idempotently
            expect(taskStart.getAttribute('aria-pressed')).toBe('true');
        });

        it('keeps the active dot through zooming and scrolling', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);

            fireEvent.click(marker('emit') as SVGSVGElement);
            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            viewport().scrollLeft = 300;
            fireEvent.scroll(viewport());

            expect(activeDot('emit')).not.toBeNull();
            expect(marker('emit').getAttribute('aria-pressed')).toBe('true');
        });

        it('clears the active dot when its attempt is no longer present', () => {
            const {rerender} = render(<MethodTimeline entries={[makeEntry({compileId: '101'})]}/>);

            fireEvent.click(marker('queued') as SVGSVGElement);
            expect(activeDot('queued')).not.toBeNull();

            rerender(<MethodTimeline entries={[makeEntry({compileId: '202'})]}/>);
            expect(plotArea().querySelector('[data-active-dot]')).toBeNull();
            expect(marker('queued').getAttribute('aria-pressed')).toBe('false');
        });

        it('Reset keeps its behavior with an active dot: base scale, scroll 0, dot kept', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);

            fireEvent.click(marker('emit') as SVGSVGElement);
            fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
            viewport().scrollLeft = 300;
            fireEvent.scroll(viewport());

            fireEvent.click(screen.getByRole('button', {name: 'Reset'}));
            expect(viewport().scrollLeft).toBe(0);
            expect(Number.parseFloat(plotArea().getAttribute('width')!)).toBe(1100);
            expect(activeDot('emit')).not.toBeNull();
        });
    });
    describe('label column placement', () => {
        it('keeps the attempt labels outside the scroll viewport so the timeline never slides under them', () => {
            render(<MethodTimeline entries={[makeEntry()]}/>);

            expect(viewport().querySelector('[data-attempt]')).toBeNull();
            // label row -> translate wrapper -> scroll-clipped area -> the label column itself
            const labelColumn = document.querySelector('[data-attempt="101"]')!.parentElement!.parentElement!.parentElement!;
            expect(viewport().contains(labelColumn)).toBe(false);
            // the label column and the scroll area share one bordered block
            expect(labelColumn.parentElement!.contains(viewport())).toBe(true);
        });

        it('follows the plot vertical scroll so rows stay aligned', () => {
            const entries = Array.from({length: 15}, (_, index) => makeEntry({
                compileId: String(100 + index),
                queuedSeconds: index,
                compileStartSeconds: index + 1,
                methodEmitSeconds: index + 2,
            }));
            render(<MethodTimeline entries={entries}/>);

            viewport().scrollTop = 88;
            fireEvent.scroll(viewport());

            const stack = document.querySelector('[data-attempt="100"]')!.parentElement!;
            expect(stack.style.transform).toBe('translateY(-88px)');
        });
    });
});
