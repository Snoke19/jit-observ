import {memo} from 'react';
import type {ScaleLinear} from 'd3';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {cn} from 'cn';
import {classificationEvent} from '@/lib/compiler-colors.ts';
import {compilationKindOf, compilerOf} from '@/lib/compilation.ts';
import {
    compileStartSeconds,
    computeInterval,
    computeMarkerPosition,
    methodEmitSeconds,
    queuedSeconds,
    validSeconds,
} from './model/geometry.ts';
import {ROW_HEIGHT_PX} from "@/features/workbench/methods/details/view/timeline/model/constants.ts";

const BAR_HEIGHT = 'h-1.5';

type TimelineRowProps = {
    attemptKey: string;
    compilation: CompilationTimelineEntry;
    selected: boolean;
    onSelect: (key: string) => void;
    timeScale: ScaleLinear<number, number>;
    timelineWidthPx: number;
};

const OUTCOME_RING: Record<'failed' | 'normal', string> = {
    failed: 'ring-destructive/30 shadow-[0_0_8px_-2px] shadow-destructive/35',
    normal: 'ring-success/30 shadow-[0_0_8px_-2px] shadow-success/35',
};

export const TimelineRow = memo(
    function TimelineRow({attemptKey, compilation, selected, onSelect, timeScale, timelineWidthPx}: TimelineRowProps) {
        const select = () => onSelect(attemptKey);

        const queuedAt = queuedSeconds(compilation);
        const startedAt = compileStartSeconds(compilation);
        const emittedAt = methodEmitSeconds(compilation);

        const queueWait = computeInterval(queuedAt, startedAt, timeScale, timelineWidthPx);
        const execution = computeInterval(startedAt, emittedAt, timeScale, timelineWidthPx);

        const fallbackTimestamp =
            validSeconds(queuedAt) ??
            validSeconds(startedAt) ??
            validSeconds(emittedAt);

        const markerPx = computeMarkerPosition(fallbackTimestamp, timeScale, timelineWidthPx);

        const statusKey: 'failed' | 'normal' = compilation.taskFailed ? 'failed' : 'normal';
        const outcomeClass = statusKey === 'failed'
            ? 'bg-destructive/70'
            : classificationEvent(compilerOf(compilation), compilationKindOf(compilation)).className;

        return (
            <div
                role="button"
                tabIndex={0}
                data-selected={selected ? 'true' : undefined}
                onClick={select}
                onKeyDown={event => {
                    if (event.key === 'Enter' || event.key === ' ') {
                        event.preventDefault();
                        select();
                    }
                }}
                className={cn(
                    'relative cursor-pointer overflow-hidden border-b border-border/70 transition-shadow last:border-0 '
                    + 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring',
                    selected ? cn('ring-1 ring-inset', OUTCOME_RING[statusKey]) : 'hover:bg-muted/30',
                )}
                style={{height: ROW_HEIGHT_PX}}
                data-outcome={statusKey}
            >
                {queueWait && (
                    <div
                        data-phase="queue-wait"
                        className={cn('absolute top-1/2 -translate-y-1/2 rounded-sm bg-warning/45', BAR_HEIGHT,)}
                        style={{
                            left: queueWait.startPx,
                            width: queueWait.widthPx,
                        }}
                    />
                )}

                {execution && (
                    <div data-phase="execution"
                         className={cn('absolute top-1/2 -translate-y-1/2 rounded-sm', outcomeClass, BAR_HEIGHT,)}
                         style={{
                             left: execution.startPx,
                             width: execution.widthPx,
                         }}
                    />
                )}

                {!queueWait && !execution && markerPx !== null && (
                    <div data-phase="marker"
                         className={cn('absolute top-1/2 h-2 w-2 -translate-x-1/2 -translate-y-1/2 rounded-full', outcomeClass)}
                         style={{left: markerPx}}
                    />
                )}
            </div>
        );
    }
);