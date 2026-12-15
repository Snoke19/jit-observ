import {type ReactNode, useMemo} from 'react';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {buildTimelinePoints} from '../model/timeline.ts';
import {CompilationTimelineChart} from './CompilationTimelineChart.tsx';

type CompilationTimelineViewProps = {
    events: CompilationTimelineEvent[];
    methodSelector?: ReactNode;
};

export function CompilationTimelineView({events, methodSelector}: CompilationTimelineViewProps) {
    const points = useMemo(() => buildTimelinePoints(events), [events]);
    const droppedCount = events.length - points.length;

    return (
        <section className="flex min-h-0 flex-col gap-4">
            <header className="flex flex-wrap items-start justify-between gap-3">
                <div>
                    <h1 className="text-lg font-semibold tracking-tight">
                        Compilation Timeline
                    </h1>
                    <p className="mt-1 text-sm text-muted-foreground">
                        JIT compilation events over JVM session time.
                    </p>
                </div>
                {methodSelector}
            </header>

            {points.length === 0 ? (
                <div className="rounded-lg border border-dashed border-border px-6 py-12 text-center">
                    <p className="text-sm text-muted-foreground">
                        {events.length === 0
                            ? 'No compilation events recorded for this session.'
                            : 'No compilation events with a valid timestamp to plot for this session.'}
                    </p>
                </div>
            ) : (
                <>
                    {droppedCount > 0 && (
                        <p className="text-xs text-muted-foreground">
                            {droppedCount} event{droppedCount === 1 ? '' : 's'} without a valid
                            timestamp {droppedCount === 1 ? 'was' : 'were'} excluded.
                        </p>
                    )}
                    <CompilationTimelineChart points={points}/>
                </>
            )}
        </section>
    );
}