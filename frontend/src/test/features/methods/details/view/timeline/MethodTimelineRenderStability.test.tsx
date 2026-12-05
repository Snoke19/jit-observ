import {act, cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';

const {renders, countRenders} = vi.hoisted(() => {
    const counters = {
        track: 0,
        list: 0,
        ruler: 0,
        zoomControls: 0,
    };

    /**
     * Counts the renders of a memoized component by wrapping the function
     * the memo holds. The counter therefore moves only when React actually
     * calls the component, not when its parent merely re-rendered.
     */
    function countRenders(component: { type: unknown }, counter: keyof typeof counters): void {
        const inner = component.type as (props: unknown) => unknown;
        component.type = (props: unknown) => {
            counters[counter] += 1;
            return inner(props);
        };
    }

    return {renders: counters, countRenders};
});

vi.mock('@/features/workbench/methods/details/view/timeline/TimelineTrack.tsx', async () => {
    const actual = await vi.importActual<typeof import('@/features/workbench/methods/details/view/timeline/TimelineTrack.tsx')>(
        '@/features/workbench/methods/details/view/timeline/TimelineTrack.tsx',
    );
    countRenders(actual.TimelineTrack, 'track');
    return actual;
});

vi.mock('@/features/workbench/methods/details/view/timeline/AttemptList.tsx', async () => {
    const actual = await vi.importActual<typeof import('@/features/workbench/methods/details/view/timeline/AttemptList.tsx')>(
        '@/features/workbench/methods/details/view/timeline/AttemptList.tsx',
    );
    countRenders(actual.AttemptList, 'list');
    return actual;
});

vi.mock('@/features/workbench/methods/details/view/timeline/TimeRuler.tsx', async () => {
    const actual = await vi.importActual<typeof import('@/features/workbench/methods/details/view/timeline/TimeRuler.tsx')>(
        '@/features/workbench/methods/details/view/timeline/TimeRuler.tsx',
    );
    countRenders(actual.TimeRuler, 'ruler');
    return actual;
});

vi.mock('@/features/workbench/methods/details/view/timeline/ZoomControls.tsx', async () => {
    const actual = await vi.importActual<typeof import('@/features/workbench/methods/details/view/timeline/ZoomControls.tsx')>(
        '@/features/workbench/methods/details/view/timeline/ZoomControls.tsx',
    );
    countRenders(actual.ZoomControls, 'zoomControls');
    return actual;
});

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
        queuedSeconds: 0,
        compileStartSeconds: 1,
        methodEmitSeconds: 2,
        iicount: null,
        nativeSize: null,
        ...overrides,
    };
}

async function flushAnimationFrame(): Promise<void> {
    await act(async () => {
        await new Promise(resolve => setTimeout(resolve, 50));
    });
}

describe('timeline render stability', () => {
    it('re-renders only the plot while zooming, leaving heading and attempt list alone', () => {
        render(<MethodTimeline entries={[makeEntry(), makeEntry({compileId: '102'})]}/>);

        const heading = screen.getByRole('heading', {name: 'Method compilation timeline'});
        const list = screen.getByRole('list', {name: 'Compilation attempts'});
        const {track, list: listRenders, ruler, zoomControls} = renders;

        // The heading and the attempt list sit outside the scrollable plot,
        // so the plot's state can never reach them.
        const viewport = screen.getByRole('region', {name: 'Compilation timeline track'});
        expect(viewport.contains(heading)).toBe(false);
        expect(viewport.contains(list)).toBe(false);

        fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));

        // The plot did update ...
        expect(renders.ruler).toBeGreaterThan(ruler);
        expect(renders.zoomControls).toBeGreaterThan(zoomControls);
        // ... and the stable parts did not.
        expect(renders.track).toBe(track);
        expect(renders.list).toBe(listRenders);
        expect(screen.getByRole('heading', {name: 'Method compilation timeline'})).toBe(heading);
        expect(screen.getByRole('list', {name: 'Compilation attempts'})).toBe(list);
    });

    it('re-renders only the plot while panning horizontally', async () => {
        render(<MethodTimeline entries={[makeEntry(), makeEntry({compileId: '102'})]}/>);

        const heading = screen.getByRole('heading', {name: 'Method compilation timeline'});
        const list = screen.getByRole('list', {name: 'Compilation attempts'});
        const {track, list: listRenders, ruler, zoomControls} = renders;

        const viewport = screen.getByRole('region', {name: 'Compilation timeline track'});
        expect(viewport.contains(heading)).toBe(false);
        expect(viewport.contains(list)).toBe(false);

        viewport.scrollLeft = 120;
        fireEvent.scroll(viewport);
        await flushAnimationFrame();

        // The ruler follows the visible window ...
        expect(renders.ruler).toBeGreaterThan(ruler);
        // ... the zoom buttons do not move with the scroll ...
        expect(renders.zoomControls).toBe(zoomControls);
        // ... and neither does the heading or the attempt list.
        expect(renders.track).toBe(track);
        expect(renders.list).toBe(listRenders);
        expect(screen.getByRole('heading', {name: 'Method compilation timeline'})).toBe(heading);
        expect(screen.getByRole('list', {name: 'Compilation attempts'})).toBe(list);
    });

    it('starts the plot at 100% when entries appear after an empty report', () => {
        const {rerender} = render(<MethodTimeline entries={[]}/>);

        // Nothing to plot yet: the empty state replaces the whole track.
        expect(screen.queryByRole('region', {name: 'Compilation timeline track'})).toBeNull();
        expect(screen.getByText('No compilation attempts were recorded.')).not.toBeNull();

        rerender(<MethodTimeline entries={[makeEntry()]}/>);

        expect(screen.getByRole('region', {name: 'Compilation timeline track'})).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('100%');
    });

    it('does re-render the stable parts when the entries change', () => {
        const {rerender} = render(<MethodTimeline entries={[makeEntry()]}/>);
        const {track, list: listRenders, ruler} = renders;

        // A different end timestamp moves the domain, so the scale and the
        // ruler really change.
        rerender(<MethodTimeline entries={[makeEntry({compileId: '102', methodEmitSeconds: 5})]}/>);

        // Control for the two cases above: the counters do move when the
        // components' inputs really change, so their flat counts above mean
        // something.
        expect(renders.track).toBeGreaterThan(track);
        expect(renders.list).toBeGreaterThan(listRenders);
        expect(renders.ruler).toBeGreaterThan(ruler);
    });
});
