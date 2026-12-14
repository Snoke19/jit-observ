import {useMemo} from 'react';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {buildTimelinePoints} from '../model/timeline.ts';
import {CompilationTimelineChart} from './CompilationTimelineChart.tsx';

type CompilationTimelineViewProps = {
    events: CompilationTimelineEvent[];
};

export function CompilationTimelineView({events}: CompilationTimelineViewProps) {
    const points = useMemo(() => buildTimelinePoints(events), [events]);

    return (
        <section className="flex min-h-0 flex-col gap-4">
            <header>
                <h1 className="text-lg font-semibold tracking-tight">
                    Compilation Timeline
                </h1>
                <p className="mt-1 text-sm text-muted-foreground">
                    JIT compilation events over JVM session time.
                </p>
            </header>

            {points.length === 0 ? (
                <div className="rounded-lg border border-dashed border-border px-6 py-12 text-center">
                    <p className="text-sm text-muted-foreground">
                        No compilation events with a valid timestamp to plot for this session.
                    </p>
                </div>
            ) : (
                <CompilationTimelineChart points={points}/>
            )}
        </section>
    );
}
