import {useMemo} from 'react';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import type {Attempt} from './model/types.ts';
import {TimelineTrack} from './TimelineTrack.tsx';

type MethodTimelineProps = {
    entries: CompilationTimelineEntry[];
};

function attemptKey(entry: CompilationTimelineEntry, index: number): string {
    return entry.compileId !== null ? String(entry.compileId) : `attempt-${index}`;
}

export default function MethodTimeline({entries}: MethodTimelineProps) {
    const attempts: Attempt[] = useMemo<Attempt[]>(
        (): Attempt[] => entries.map((entry: CompilationTimelineEntry, index: number): Attempt => ({
            key: attemptKey(entry, index),
            entry,
        })),
        [entries],
    );

    return (
        <section className="rounded-[14px] border border-border bg-card p-5 text-card-foreground">
            <TimelineTrack attempts={attempts}/>
        </section>
    );
}