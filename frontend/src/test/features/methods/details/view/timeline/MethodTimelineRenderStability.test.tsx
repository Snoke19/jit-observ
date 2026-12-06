import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';

const {countRenders} = vi.hoisted(() => {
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
    const actual = await vi.importActual<typeof import('@/features/workbench/methods/details/view/timeline/AttemptRows.tsx')>(
        '@/features/workbench/methods/details/view/timeline/AttemptList.tsx',
    );
    countRenders(actual.AttemptRows, 'list');
    return actual;
});

vi.mock('@/features/workbench/methods/details/view/timeline/TimeRuler.tsx', async () => {
    const actual = await vi.importActual<typeof import('@/features/workbench/methods/details/view/timeline/ruler/TimeRuler.tsx')>(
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

describe('timeline render stability', () => {
    it('starts the plot at 100% when entries appear after an empty report', () => {
        const {rerender} = render(<MethodTimeline entries={[]}/>);

        // Nothing to plot yet: the empty state replaces the whole track.
        expect(screen.queryByRole('region', {name: 'Compilation timeline track'})).toBeNull();
        expect(screen.getByText('No compilation attempts were recorded.')).not.toBeNull();

        rerender(<MethodTimeline entries={[makeEntry()]}/>);

        expect(screen.getByRole('region', {name: 'Compilation timeline track'})).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Reset zoom to 100%'}).textContent).toBe('100%');
    });
});
