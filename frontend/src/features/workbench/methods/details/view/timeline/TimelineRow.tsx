import {memo} from 'react';
import type {ScaleLinear} from 'd3';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {cn} from 'cn';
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

        const outcomeClass = compilation.stale
            ? 'bg-muted-foreground/45'
            : compilation.taskFailed
                ? 'bg-destructive/70'
                : 'bg-chart-1';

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
                    'relative cursor-pointer overflow-hidden border-b border-border/70 transition-colors last:border-0 '
                    + 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring',
                    selected ? 'bg-accent ring-1 ring-inset ring-primary/40' : 'hover:bg-muted/30',
                )}
                style={{height: ROW_HEIGHT_PX}}
                data-outcome={compilation.stale ? 'stale' : compilation.taskFailed ? 'failed' : 'normal'}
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
    });