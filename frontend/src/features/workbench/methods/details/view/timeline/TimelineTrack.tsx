import {memo, useRef} from 'react';
import type {Attempt} from './model/types.ts';
import {AttemptRows} from './AttemptRows.tsx';
import {TimelineViewport} from './TimelineViewport.tsx';

const FRAME_CLASS = 'mt-3 flex max-h-96 overflow-hidden rounded-[10px] border border-border';

type TimelineTrackProps = {
    attempts: Attempt[];
};

export const TimelineTrack = memo(function TimelineTrack({attempts}: TimelineTrackProps) {
    const frameRef = useRef<HTMLDivElement>(null);
    const listRef = useRef<HTMLDivElement>(null);

    return (
        <div className="relative">
            <h2 className="font-semibold">
                Method compilation timeline
            </h2>

            {attempts.length === 0 ? (
                <div className={FRAME_CLASS}>
                    <div
                        className="flex min-h-32 w-full items-center justify-center px-3 py-4 text-center text-xs text-muted-foreground">
                        No compilation attempts were recorded.
                    </div>
                </div>
            ) : (
                <div ref={frameRef} className={FRAME_CLASS}>
                    <AttemptRows attempts={attempts} listRef={listRef}/>
                    <TimelineViewport attempts={attempts} listRef={listRef} frameRef={frameRef}/>
                </div>
            )}
        </div>
    );
});