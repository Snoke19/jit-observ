import {act, cleanup, fireEvent, render, screen, within} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {MethodTimeline} from '@/features/workbench/methods/details/MethodTimeline.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

afterEach(cleanup);

function makeEntry(overrides: Partial<CompilationTimelineEntry> = {}): CompilationTimelineEntry {
    return {
        compileId: '101',
        failureReason: null,
        failed: false,
        stale: false,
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

describe('MethodTimeline', () => {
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

        const scrollContainer = axis.closest('[data-slot="scroll-area-viewport"]') as HTMLDivElement;
        Object.defineProperty(scrollContainer, 'clientWidth', {configurable: true, value: 1308});
        scrollContainer.scrollLeft = 5000;
        fireEvent.scroll(scrollContainer);

        const tickLabels = within(axis).getAllByText(/ms|s|min/);
        expect(tickLabels.length).toBeGreaterThanOrEqual(5);

        const tickXs = tickLabels.map(node => Number.parseFloat(node.getAttribute('x')!));
        for (const tickX of tickXs) {
            expect(tickX).toBeGreaterThanOrEqual(5000);
            expect(tickX).toBeLessThanOrEqual(6100);
        }

        const spacing = tickXs[1] - tickXs[0];
        expect(spacing).toBeGreaterThan(40);
        expect(spacing).toBeLessThan(250);
    });

    it('prevents default browser zoom on Ctrl+wheel while zooming the plot', () => {
        render(<MethodTimeline entries={[makeEntry()]}/>);

        const plot = screen.getByRole('group', {name: 'Compilation events by attempt'});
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
        expect(Number.parseFloat(zeroTick.getAttribute('x')!)).toBeGreaterThanOrEqual(16);

        const queuedCircle = screen.getByText('Queued at 0 s').closest('circle')!;
        expect(Number.parseFloat(queuedCircle.getAttribute('cx')!)).toBe(Number.parseFloat(zeroTick.getAttribute('x')!));
    });

    it('scrolls back to 0 when Reset is clicked after zooming', () => {
        render(<MethodTimeline
            entries={[makeEntry({queuedSeconds: 0, compileStartSeconds: 1, methodEmitSeconds: 2})]}/>);

        const axis = screen.getByRole('img', {name: 'Elapsed log time axis'});
        const scrollContainer = axis.closest('[data-slot="scroll-area-viewport"]') as HTMLDivElement;

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
        scrollContainer.scrollLeft = 300;
        fireEvent.scroll(scrollContainer);

        fireEvent.click(screen.getByRole('button', {name: 'Reset'}));
        expect(scrollContainer.scrollLeft).toBe(0);
    });

    it('draws the left segment red instead of queue-wait yellow when compilation failed', () => {
        render(
            <MethodTimeline
                entries={[makeEntry({failed: true, queuedSeconds: 1, compileStartSeconds: 2, methodEmitSeconds: null})]}
            />,
        );

        const plot = screen.getByRole('group', {name: 'Compilation events by attempt'});
        const segment = plot.querySelector('rect[height="4"]');
        expect(segment?.getAttribute('fill')).toBe('rgba(240, 85, 61, 0.42)');
    });
});
