import {memo, useCallback, useMemo, useState} from 'react';
import type {Attempt} from './types.ts';
import {CompilationDetails} from '../CompilationDetails.tsx';
import {CompileTimelineChart} from '@/features/workbench/methods/details/view/timeline/CompileTimelineChart.tsx';

const FRAME_CLASS = 'mt-3 flex max-h-96 overflow-y-auto overflow-x-hidden rounded-[10px] border border-border';

type TimelineTrackProps = {
    attempts: Attempt[];
};

export const TimelineTrack = memo(function TimelineTrack({attempts}: TimelineTrackProps) {
    const [selectedAttemptKey, setSelectedAttemptKey] = useState<string | null>(() => attempts[0]?.key ?? null);

    const handleSelect = useCallback((key: string) => setSelectedAttemptKey(key), []);

    const effectiveSelectedKey = useMemo(() => {
        if (selectedAttemptKey === null) return null;
        if (attempts.length === 0) return null;
        if (!attempts.some(attempt => attempt.key === selectedAttemptKey)) {
            return attempts[0].key;
        }
        return selectedAttemptKey;
    }, [attempts, selectedAttemptKey]);

    const selectedAttempt = attempts.find(attempt => attempt.key === effectiveSelectedKey) ?? attempts[0] ?? null;

    return (
        <div>
            <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
                <h2 className="font-semibold">Method compilation timeline</h2>
            </div>

            {attempts.length === 0 ? <EmptyState/> : (
                <div className={FRAME_CLASS}>
                    <CompileTimelineChart
                        data={attempts}
                        selectedAttemptKey={effectiveSelectedKey}
                        onSelect={handleSelect}
                    />
                </div>
            )}

            {selectedAttempt
                ? <CompilationDetails compilation={selectedAttempt.entry}/>
                : <EmptyDetails/>}
        </div>
    );
});

function EmptyDetails() {
    return (
        <section className="mt-4 border-t border-border pt-4">
            <h2 className="text-[14.5px] font-semibold tracking-tight">Compilation details</h2>
            <p className="mt-1 text-xs text-muted-foreground">
                Select a compilation event in the timeline to inspect its details.
            </p>
        </section>
    );
}

function EmptyState() {
    return (
        <div className={FRAME_CLASS}>
            <div
                className="flex min-h-32 w-full items-center justify-center px-3 py-4 text-center text-xs text-muted-foreground">
                No compilation attempts were recorded.
            </div>
        </div>
    );
}
