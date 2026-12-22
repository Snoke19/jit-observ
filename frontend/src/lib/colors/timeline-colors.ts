import {classificationEvent} from './compiler-colors.ts';
import type {CompilationKind} from '../api/types/compilationKind.ts';
import type {Compiler} from '../api/types/compiler.ts';
import {CompilationTimelineEventType} from '../api/types/compilationTimelineEventType.ts';
import type {CompilationTimelineEvent} from '../api/types.ts';

/**
 * Shared colors for the Method Details timeline, used by both the DOM bars
 * in `TimelineRow` and the selected-method points in the Compilation
 * Timeline chart.
 */
export type TimelineColor = {
    className: string;
    token: string;
    alpha?: number;
    outline?: boolean;
};

export const TIMELINE_QUEUE_COLOR: TimelineColor = {
    className: 'bg-warning/45',
    token: '--warning',
    alpha: 0.45,
};

export const TIMELINE_FAILED_BAR_COLOR: TimelineColor = {
    className: 'bg-destructive/70',
    token: '--destructive',
    alpha: 0.7,
};

export const TIMELINE_FAILED_MARKER_COLOR: TimelineColor = {
    className: 'bg-destructive',
    token: '--destructive',
};

export const TIMELINE_INSTALLED_MARKER_COLOR: TimelineColor = {
    className: 'bg-success',
    token: '--success',
};

export function timelineExecutionColor(
    compiler: Compiler | null,
    kind: CompilationKind | null,
): TimelineColor {
    const {className, token, outline} = classificationEvent(compiler, kind);
    return {className, token, outline};
}

export function timelineEventPointColor(
    event: Pick<CompilationTimelineEvent, 'type' | 'compiler' | 'compilationKind'>,
): TimelineColor {
    return event.type === CompilationTimelineEventType.QUEUE
        ? TIMELINE_QUEUE_COLOR
        : timelineExecutionColor(event.compiler, event.compilationKind);
}
