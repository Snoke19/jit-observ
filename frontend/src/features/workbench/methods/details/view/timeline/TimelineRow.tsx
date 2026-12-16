import {memo} from 'react';
import type {ScaleLinear} from 'd3';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {cn} from 'cn';
import {
    TIMELINE_FAILED_BAR_COLOR,
    TIMELINE_FAILED_MARKER_COLOR,
    TIMELINE_INSTALLED_MARKER_COLOR,
    TIMELINE_QUEUE_COLOR,
    timelineExecutionColor,
} from '@/lib/timeline-colors.ts';
import {compilationKindOf, compilerOf} from '@/lib/compilation.ts';
import {
    compileStartSeconds,
    computeInterval,
    computeMarkerPosition,
    methodEmitSeconds,
    queuedSeconds,
    taskDoneSeconds,
    validSeconds,
} from './model/geometry.ts';
import {ROW_HEIGHT_PX} from '@/features/workbench/methods/details/view/timeline/model/constants.ts';

const BAR_HEIGHT = 'h-1.5';
const MIN_QUEUE_WAIT_WIDTH_PX = 3;
const MIN_EXECUTION_WIDTH_PX = 3;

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
    function TimelineRow({
                             attemptKey,
                             compilation,
                             selected,
                             onSelect,
                             timeScale,
                             timelineWidthPx,
                         }: TimelineRowProps) {
        const select = () => onSelect(attemptKey);

        const queuedAt = queuedSeconds(compilation);
        const startedAt = compileStartSeconds(compilation);
        const emittedAt = methodEmitSeconds(compilation);
        const taskDoneAt = taskDoneSeconds(compilation);

        const queueWait = computeInterval(queuedAt, startedAt, timeScale, timelineWidthPx);
        const execution = computeInterval(startedAt, emittedAt, timeScale, timelineWidthPx);

        const executionPx = execution
            ? {
                startPx: execution.startPx,
                widthPx: Math.max(
                    0,
                    Math.min(
                        Math.max(execution.widthPx, MIN_EXECUTION_WIDTH_PX),
                        timelineWidthPx - execution.startPx,
                    ),
                ),
            }
            : null;

        const outcomeMarker = (() => {
            const failed = compilation.taskFailed;
            const installed = compilation.installed;

            if (failed) {
                const x = computeMarkerPosition(taskDoneAt, timeScale, timelineWidthPx);
                return x === null ? null : (
                    <div data-phase="outcome-failed"
                         className={cn('absolute top-1/2 z-10 h-2 w-2 -translate-x-1/2 -translate-y-1/2 rotate-45', TIMELINE_FAILED_MARKER_COLOR.className)}
                         style={{left: x}}
                    />
                );
            }

            if (installed) {
                const x = computeMarkerPosition(emittedAt, timeScale, timelineWidthPx);
                return x === null ? null : (
                    <div data-phase="outcome-installed"
                         className={cn('absolute top-1/2 z-10 h-2 w-2 -translate-x-1/2 -translate-y-1/2 rounded-full', TIMELINE_INSTALLED_MARKER_COLOR.className)}
                         style={{left: x}}
                    />
                );
            }

            return null;
        })();

        const queuedTime = validSeconds(queuedAt);
        const startedTime = validSeconds(startedAt);

        const queueWaitPx = (() => {
            if (!execution || queuedTime === null || startedTime === null) {
                return queueWait;
            }

            if (queuedTime > startedTime) {
                return queueWait;
            }

            if (queueWait && queueWait.widthPx >= MIN_QUEUE_WAIT_WIDTH_PX) {
                return queueWait;
            }

            const widthPx = Math.min(
                MIN_QUEUE_WAIT_WIDTH_PX,
                execution.startPx,
            );

            return {
                startPx: execution.startPx - widthPx,
                widthPx,
            };
        })();

        const fallbackTimestamp =
            validSeconds(queuedAt) ??
            validSeconds(startedAt) ??
            validSeconds(emittedAt);

        const markerPx = computeMarkerPosition(fallbackTimestamp, timeScale, timelineWidthPx);

        const statusKey: 'failed' | 'normal' = compilation.taskFailed ? 'failed' : 'normal';
        const outcomeClass = statusKey === 'failed'
            ? TIMELINE_FAILED_BAR_COLOR.className
            : timelineExecutionColor(compilerOf(compilation), compilationKindOf(compilation)).className;

        return (
            <div role="button"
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
                {queueWaitPx && (
                    <div
                        data-phase="queue-wait"
                        className={cn('absolute top-1/2 -translate-y-1/2 rounded-sm', TIMELINE_QUEUE_COLOR.className, BAR_HEIGHT,)}
                        style={{
                            left: queueWaitPx.startPx,
                            width: queueWaitPx.widthPx,
                        }}
                    />
                )}
                {executionPx && executionPx.widthPx > 0 && (
                    <div data-phase="execution"
                         className={cn('absolute top-1/2 -translate-y-1/2 rounded-sm', outcomeClass, BAR_HEIGHT,)}
                         style={{
                             left: executionPx.startPx,
                             width: executionPx.widthPx,
                         }}
                    />
                )}
                {outcomeMarker}
                {!outcomeMarker && !queueWaitPx && !executionPx && markerPx !== null && (
                    <div data-phase="marker"
                         className={cn('absolute top-1/2 h-2 w-2 -translate-x-1/2 -translate-y-1/2 rounded-full', outcomeClass)}
                         style={{left: markerPx}}
                    />
                )}
            </div>
        );
    }
);