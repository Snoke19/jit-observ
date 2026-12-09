import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import MethodTimeline from "@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx";

const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');

beforeEach(() => {
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {configurable: true, value: 200});
});

afterEach(() => {
    cleanup();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
});

function makeEntry(queuedSeconds: number, compileStartSeconds: number, methodEmitSeconds: number): CompilationTimelineEntry {
    return {
        compileId: '101',
        failureReason: null,
        failed: false,
        stale: false,
        emitted: true,
        compiler: 'C2',
        compilationKind: null,
        level: 'LEVEL_4',
        queuedSeconds,
        compileStartSeconds,
        methodEmitSeconds,
        iicount: null,
        nativeSize: null,
        osrBci: null,
        bytes: null,
        count: null,
        backEdgeCount: null,
        blocking: null,
    };
}

describe('MethodTimeline memoization and tick formatting', () => {
    it('reuses attempts when zoom changes', () => {
        const entries = [makeEntry(0, 0.5, 0.75)];
        const map = vi.spyOn(entries, 'map');
        render(<MethodTimeline entries={entries}/>);

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));

        expect(map).toHaveBeenCalledTimes(1);
    });

    it('formats sub-second tick intervals in milliseconds and larger intervals in seconds', () => {
        const {container, rerender} = render(
            <MethodTimeline entries={[makeEntry(0, 0.0005, 0.0005)]}/>,
        );
        const rulerLabels = () => [...container.querySelectorAll('.sticky span')].map(label => label.textContent);

        expect(rulerLabels().some(label => label?.endsWith(' ms'))).toBe(true);
        expect(rulerLabels().every(label => !/\.\d+0+ ms$/.test(label ?? ''))).toBe(true);

        rerender(<MethodTimeline entries={[makeEntry(0, 2, 5)]}/>);
        expect(rulerLabels().some(label => label?.endsWith(' s'))).toBe(true);
        expect(rulerLabels().some(label => label?.endsWith(' ms'))).toBe(false);

        rerender(<MethodTimeline entries={[makeEntry(0, 300, 600)]}/>);
        expect(rulerLabels().some(label => label?.endsWith(' min'))).toBe(true);
    });

    it.each([
        [0.4, '200 ms'],
        [0.1, '50 ms'],
        [0.005, '2 ms'],
    ])('formats tick labels cleanly for a %.3f-second timeline', (endSeconds, label) => {
        const {container} = render(
            <MethodTimeline entries={[makeEntry(0, endSeconds, endSeconds)]}/>,
        );

        expect([...container.querySelectorAll('.sticky span')].map(tick => tick.textContent)).toContain(label);
    });

    it('keeps the ruler bounded by a very short final timestamp', () => {
        const {container} = render(<MethodTimeline entries={[makeEntry(0, 0.0001, 0.0001)]}/>);

        expect([...container.querySelectorAll('.sticky span')].map(tick => tick.textContent)).toContain('0.1 ms');
    });
});
