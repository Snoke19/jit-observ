import {cleanup, render, screen, within} from '@testing-library/react';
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

function renderView(timelineEvents: CompilationTimelineEvent[]) {
    return render(
        <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/compilation-timeline']}>
            <Routes>
                <Route
                    path="/workspaces/:workspaceId/sessions/:sessionId/compilation-timeline"
                    element={<CompilationTimelineView events={timelineEvents}/>}
                />
            </Routes>
        </MemoryRouter>,
    );
}

function metricValue(container: HTMLElement, label: string): string | null {
    const group = within(container).getByText(label).closest('div');
    return group?.querySelector('dd')?.textContent ?? null;
}

afterEach(() => cleanup());

describe('CompilationTimelineView', () => {
    it('shows the page heading and description', () => {
        renderView(events);

        expect(screen.getByRole('heading', {name: 'Compilation Timeline'})).toBeTruthy();
        expect(screen.getByText(/Global JIT compilation activity over JVM session time/)).toBeTruthy();
    });

    it('summarizes total, QUEUE, NMETHOD, C1, C2 and OSR counts', () => {
        const {container} = renderView(events);

        const metrics = container.querySelector('dl');
        expect(metrics).not.toBeNull();
        expect(metricValue(metrics as HTMLElement, 'Total events')).toBe('2');
        expect(metricValue(metrics as HTMLElement, 'QUEUE')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'NMETHOD')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'C1')).toBe('0');
        expect(metricValue(metrics as HTMLElement, 'C2')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'OSR')).toBe('1');
    });

    it('counts queue, C1 and C2 events across a mixed dataset', () => {
        const {container} = renderView(mixedEvents);

        const metrics = container.querySelector('dl');
        expect(metrics).not.toBeNull();
        expect(metricValue(metrics as HTMLElement, 'Total events')).toBe('3');
        expect(metricValue(metrics as HTMLElement, 'QUEUE')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'NMETHOD')).toBe('2');
        expect(metricValue(metrics as HTMLElement, 'C1')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'C2')).toBe('1');
        expect(metricValue(metrics as HTMLElement, 'OSR')).toBe('0');
    });

    it('shows an empty state when no events were recorded', () => {
        renderView([]);

        expect(screen.getByText('No compilation events were recorded for this session.')).toBeTruthy();
        expect(screen.queryByText('Compilation events were recorded, but none have valid timestamps.')).toBeNull();
    });

    it('shows a distinct empty state when events have no valid timestamps', () => {
        renderView([
            {
                type: 'QUEUE',
                timestampSeconds: null,
                method: {methodId: 'method-1', name: 'run'},
                compiler: null,
                compilationKind: null,
                level: 'LEVEL_3',
            },
            {
                type: 'NMETHOD',
                timestampSeconds: Number.NaN,
                method: {methodId: 'method-1', name: 'run'},
                compiler: 'C2',
                compilationKind: null,
                level: 'LEVEL_4',
            },
        ]);

        expect(screen.getByText('Compilation events were recorded, but none have valid timestamps.')).toBeTruthy();
        expect(screen.queryByText('No compilation events were recorded for this session.')).toBeNull();
    });
});
