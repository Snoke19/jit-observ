import {cleanup, fireEvent, render, screen, within} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router';
import {afterEach, describe, expect, it} from 'vitest';
import {CompilationTimelineView} from '@/features/workbench/compilation-timeline/view/CompilationTimelineView.tsx';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

const events: CompilationTimelineEvent[] = [
    {
        type: 'QUEUE',
        timestampSeconds: 0.1,
        method: {methodId: 'method-1', name: 'run'},
        compiler: 'C2',
        compilationKind: 'OSR',
        level: 'LEVEL_4',
    },
    {
        type: 'NMETHOD',
        timestampSeconds: 0.2,
        method: {methodId: 'method-1', name: 'run'},
        compiler: 'C2',
        compilationKind: 'OSR',
        level: 'LEVEL_4',
    },
];

const mixedEvents: CompilationTimelineEvent[] = [
    {
        type: 'QUEUE',
        timestampSeconds: 0.1,
        method: {methodId: 'method-1', name: 'run'},
        compiler: null,
        compilationKind: null,
        level: 'LEVEL_3',
    },
    {
        type: 'NMETHOD',
        timestampSeconds: 0.15,
        method: {methodId: 'method-2', name: 'parse'},
        compiler: 'C1',
        compilationKind: null,
        level: 'LEVEL_3',
    },
    {
        type: 'NMETHOD',
        timestampSeconds: 0.2,
        method: {methodId: 'method-1', name: 'run'},
        compiler: 'C2',
        compilationKind: null,
        level: 'LEVEL_4',
    },
];

function renderView(timelineEvents: CompilationTimelineEvent[],
                    sessionName?: string) {
    return render(
        <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/compilation-timeline']}>
            <Routes>
                <Route
                    path="/workspaces/:workspaceId/sessions/:sessionId/compilation-timeline"
                    element={
                        <CompilationTimelineView
                            events={timelineEvents}
                            sessionName={sessionName}
                        />
                    }
                />
            </Routes>
        </MemoryRouter>,
    );
}

function metricValue(container: HTMLElement, label: string): string | null {
    const group = within(container).getByText(label).closest('div');
    return group?.querySelector('dd')?.textContent ?? null;
}

const chartName = /Cumulative compilation events over time/;

afterEach(() => cleanup());

describe('CompilationTimelineView', () => {
    it('draws the cumulative line linearly with colored dots for every event', () => {
        const {container} = renderView(mixedEvents);

        // Every event gets a colored dot, classed by its marker kind: one
        // queue (method-1), one C1 nmethod (method-2) and one C2 nmethod.
        const queueMarkers = container.querySelector('[data-marker-kind="queue"]')?.getAttribute('d') ?? '';
        const c1Markers = container.querySelector('[data-marker-kind="c1"]')?.getAttribute('d') ?? '';
        const c2Markers = container.querySelector('[data-marker-kind="c2"]')?.getAttribute('d') ?? '';
        expect(queueMarkers).not.toBe('');
        expect(c1Markers).not.toBe('');
        expect(c2Markers).not.toBe('');
        expect(container.querySelector('[data-marker-kind="other"]')?.getAttribute('d')).toBeFalsy();
        expect(screen.getByText('Queued')).toBeTruthy();

        const linePaths = [...container.querySelectorAll('path[stroke-width="2.5"]')];
        expect(linePaths).toHaveLength(1);
        const linePath = linePaths[0].getAttribute('d') ?? '';
        // curveLinear joins consecutive points with 'L' segments (straight
        // interpolation) — no horizontal/vertical staircase steps ('H'/'V').
        expect(linePath).toContain('L');
        expect(linePath).not.toMatch(/[HV]/);
        // The line still starts at the first event's plotted position.
        expect(Number(linePath.slice(1).split(',')[0])).toBeGreaterThan(0);

        // The area under the line uses the same linear interpolation.
        const areaPath = container.querySelector('path[fill][fill-opacity]')?.getAttribute('d') ?? '';
        expect(areaPath).toContain('L');
        expect(areaPath).not.toMatch(/[HV]/);

        // Dots sit at the events' global cumulative counts: the queue is
        // event 1 of 3 and the last nmethod is event 3 of 3, so the queue
        // dot is lower (larger SVG y) and further left than the nmethod dot.
        const firstOf = (path: string) => path.match(/M(-?[\d.]+),(-?[\d.]+)/);
        const queuePoint = firstOf(queueMarkers);
        const nmethodPoint = firstOf(c2Markers);
        expect(queuePoint).not.toBeNull();
        expect(nmethodPoint).not.toBeNull();
        expect(Number(nmethodPoint?.[2])).toBeLessThan(Number(queuePoint?.[2]));
        expect(Number(nmethodPoint?.[1])).toBeGreaterThan(Number(queuePoint?.[1]));
    });

    it('summarizes the session and plots queue and nmethod markers', () => {
        const {container} = renderView(events, 'checkout');

        expect(screen.getByRole('heading', {name: 'Compilation Timeline'})).toBeTruthy();
        expect(screen.getByText(/Global JIT compilation activity over JVM session time/)).toBeTruthy();
        expect(screen.getByText(/checkout/)).toBeTruthy();

        const metrics = container.querySelector('dl');
        expect(metrics).not.toBeNull();
        expect(metricValue(metrics as HTMLElement, 'Total events')).toBe('2');
        expect(metricValue(metrics as HTMLElement, 'QUEUE')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'NMETHOD')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'C1')).toBe('0');
        expect(metricValue(metrics as HTMLElement, 'C2')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'OSR')).toBe('1');

        expect(screen.getByRole('group', {name: chartName})).toBeTruthy();
        expect(screen.getByText('Elapsed JVM time (seconds)')).toBeTruthy();
        expect(screen.getByText('Cumulative events')).toBeTruthy();

        // The cumulative line starts at the first event, not at an empty
        // zero baseline.
        const linePath = container.querySelector('path[stroke]')?.getAttribute('d') ?? '';
        expect(Number(linePath.slice(1).split(',')[0])).toBeGreaterThan(0);

        // Colored dots are drawn for the queue and nmethod events.
        expect(container.querySelector('[data-marker-kind="queue"]')?.getAttribute('d')).not.toBe('');
        expect(container.querySelector('[data-marker-kind="c2"]')?.getAttribute('d')).not.toBe('');
        expect(container.querySelector('[data-marker-kind="c1"]')?.getAttribute('d')).toBe('');
    });

    it('selects events from the keyboard and shows the event details', () => {
        renderView(events);

        expect(screen.queryByRole('region', {name: 'Selected compilation event'})).toBeNull();
        expect(screen.getByText('Select an event on the chart to inspect its details.')).toBeTruthy();

        const chart = screen.getByRole('group', {name: chartName});
        fireEvent.keyDown(chart, {key: 'ArrowRight'});

        let selected = screen.getByRole('region', {name: 'Selected compilation event'});
        expect(within(selected).getByRole('heading', {name: 'Queued'})).toBeTruthy();
        expect(within(selected).getByText('0.1 s')).toBeTruthy();

        fireEvent.keyDown(chart, {key: 'ArrowRight'});

        selected = screen.getByRole('region', {name: 'Selected compilation event'});
        expect(within(selected).getByRole('heading', {name: 'NMethod emitted'})).toBeTruthy();
        expect(within(selected).getByText('OSR')).toBeTruthy();
        expect(within(selected).getByText('L4')).toBeTruthy();
        expect(within(selected).getByRole('link', {name: 'run'}).getAttribute('href'))
            .toBe('/workspaces/ws-1/sessions/sess-1/methods/method-1');
    });

    it('shows the full method signature as a wrapping link with a title', () => {
        const signature = 'int com.example.deep.package.SomeService.run(long, java.lang.String)';
        renderView([{
            type: 'NMETHOD',
            timestampSeconds: 1.5,
            method: {methodId: 'method-1', name: signature},
            compiler: 'C2',
            compilationKind: null,
            level: 'LEVEL_4',
        }]);

        fireEvent.keyDown(screen.getByRole('group', {name: chartName}), {key: 'Home'});

        const selected = screen.getByRole('region', {name: 'Selected compilation event'});
        const link = within(selected).getByRole('link', {name: signature});
        expect(link.getAttribute('href'))
            .toBe('/workspaces/ws-1/sessions/sess-1/methods/method-1');
        expect(link.getAttribute('title')).toBe(signature);
        expect(link.textContent).toBe(signature);
        expect(link.className).toContain('break-all');
    });

    it('falls back to the method id when the resolved method has no name', () => {
        renderView([{
            type: 'QUEUE',
            timestampSeconds: 1.5,
            method: {methodId: 'method-9', name: null},
            compiler: null,
            compilationKind: null,
            level: null,
        }]);

        fireEvent.keyDown(screen.getByRole('group', {name: chartName}), {key: 'Home'});

        const selected = screen.getByRole('region', {name: 'Selected compilation event'});
        expect(within(selected).getByRole('link', {name: 'method-9'}).getAttribute('href'))
            .toBe('/workspaces/ws-1/sessions/sess-1/methods/method-9');
    });

    it('shows Method not resolved when the event has no method reference', () => {
        renderView([{
            type: 'NMETHOD',
            timestampSeconds: 1.5,
            method: null,
            compiler: null,
            compilationKind: null,
            level: null,
        }]);

        fireEvent.keyDown(screen.getByRole('group', {name: chartName}), {key: 'Home'});

        const selected = screen.getByRole('region', {name: 'Selected compilation event'});
        expect(within(selected).getByText('Method not resolved')).toBeTruthy();
        expect(within(selected).queryByRole('link')).toBeNull();
    });

    it('resets the selection when the dataset changes', () => {
        const app = (timelineEvents: CompilationTimelineEvent[]) => (
            <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/compilation-timeline']}>
                <Routes>
                    <Route
                        path="/workspaces/:workspaceId/sessions/:sessionId/compilation-timeline"
                        element={<CompilationTimelineView events={timelineEvents}/>}
                    />
                </Routes>
            </MemoryRouter>
        );
        const {container, rerender} = render(app(mixedEvents));

        const chart = screen.getByRole('group', {name: chartName});
        fireEvent.keyDown(chart, {key: 'End'});
        expect(screen.getByRole('region', {name: 'Selected compilation event'})).toBeTruthy();
        expect(container.querySelector('[data-marker-kind="c2"]')).not.toBeNull();

        // The same mounted view receives a new dataset: the old selection
        // index must not be reinterpreted against the new points.
        rerender(app(events));

        expect(screen.queryByRole('region', {name: 'Selected compilation event'})).toBeNull();
        // The new dataset's own dots are plotted; only the stale selection
        // (and its highlight ring) is gone.
        expect(container.querySelector('[data-marker-kind="queue"]')?.getAttribute('d')).not.toBe('');
        expect(container.querySelector('[data-marker-kind="c2"]')?.getAttribute('d')).not.toBe('');
        expect(screen.getByText('Select an event on the chart to inspect its details.')).toBeTruthy();
        expect(screen.getByText(/2 plotted events/)).toBeTruthy();
    });

    it('shows an empty state when no event can be plotted', () => {
        renderView([]);

        expect(screen.getByText('No compilation events')).toBeTruthy();
        expect(screen.queryByRole('group', {name: chartName})).toBeNull();
    });
});
