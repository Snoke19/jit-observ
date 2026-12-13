import {useMemo} from 'react';
import {useParams} from 'react-router';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import {buildTimelinePoints, summarizeTimeline} from '../model/timeline.ts';
import {useTimelineSelection} from '../hooks/useTimelineSelection.ts';
import {TimelineSummary} from './TimelineSummary.tsx';
import {SelectedEventPanel} from './SelectedEventPanel.tsx';

type CompilationTimelineViewProps = {
    events: CompilationTimelineEvent[];
};

export function CompilationTimelineView({events}: CompilationTimelineViewProps) {
    const {workspaceId, sessionId} = useParams();
    const points = useMemo(() => buildTimelinePoints(events), [events]);
    const summary = useMemo(() => summarizeTimeline(events), [events]);
    const sessionBase = workspaceId && sessionId ? sessionPath(workspaceId, sessionId) : null;
    const selection = useTimelineSelection(events);
    const selectedPoint = selection.index === null ? null : points[selection.index] ?? null;

    return (
        <section className="flex min-h-0 flex-col gap-4">
            <header className="flex flex-wrap items-start justify-between gap-3">
                <div>
                    <h1 className="text-lg font-semibold tracking-tight">
                        Compilation Timeline
                    </h1>
                </div>
            </header>

            <TimelineSummary summary={summary}/>

            {points.length === 0 ? (
                <EmptyTimeline/>
            ) : (
                <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_22rem]">
                    {selectedPoint ? (
                        <SelectedEventPanel event={selectedPoint.event} sessionBaseUrl={sessionBase}/>
                    ) : (
                        <SelectionHint/>
                    )}
                </div>
            )}
        </section>
    );
}

function EmptyTimeline() {
    return (
        <div className="rounded-lg border border-dashed border-border px-6 py-12 text-center">
            <p className="font-medium">No compilation events</p>
            <p className="mt-1 text-sm text-muted-foreground">
                This session's log recorded no timestamped queue or nmethod events.
            </p>
        </div>
    );
}

function SelectionHint() {
    return (
        <p className="rounded-xl border border-dashed border-border bg-card/40 px-4 py-6 text-center text-sm text-muted-foreground">
            Select an event on the chart to inspect its details.
        </p>
    );
}