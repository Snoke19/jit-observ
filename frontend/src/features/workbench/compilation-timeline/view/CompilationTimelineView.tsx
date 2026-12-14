import {useMemo} from 'react';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {buildTimelinePoints, summarizeTimeline} from '../model/timeline.ts';
import {TimelineSummary} from './TimelineSummary.tsx';

type CompilationTimelineViewProps = {
    events: CompilationTimelineEvent[];
};

export function CompilationTimelineView({events}: CompilationTimelineViewProps) {
    const summary = useMemo(() => summarizeTimeline(events), [events]);
    const hasValidTimestamps = useMemo(() => buildTimelinePoints(events).length > 0, [events]);

    return (
        <section className="flex min-h-0 flex-col gap-4">
            <header className="flex flex-wrap items-start justify-between gap-3">
                <div>
                    <h1 className="text-lg font-semibold tracking-tight">
                        Compilation Timeline
                    </h1>
                    <p className="mt-1 text-sm text-muted-foreground">
                        Global JIT compilation activity over JVM session time.
                    </p>
                </div>
            </header>

            <TimelineSummary summary={summary}/>

            {events.length === 0 ? (
                <EmptyTimeline message="No compilation events were recorded for this session."/>
            ) : !hasValidTimestamps ? (
                <EmptyTimeline message="Compilation events were recorded, but none have valid timestamps."/>
            ) : null}
        </section>
    );
}

type EmptyTimelineProps = {
    message: string;
};

function EmptyTimeline({message}: EmptyTimelineProps) {
    return (
        <div className="rounded-lg border border-dashed border-border px-6 py-12 text-center">
            <p className="text-sm text-muted-foreground">{message}</p>
        </div>
    );
}
