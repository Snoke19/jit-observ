import {
    COMPILATION_TIMELINE_EVENT_TYPE_LABELS,
    CompilationTimelineEventType,
} from '@/lib/api/types/compilationTimelineEventType.ts';

/**
 * Central color mapping for compilation timeline event types.
 *
 * Event type is a distinct dimension from compiler classification (see
 * `src/lib/compiler-colors.ts`) and level (see `src/lib/level-colors.ts`), so
 * badges use their own `--timeline-event-*` tokens (see `src/index.css` for
 * the QUEUE-quieter / NMETHOD-more-prominent intent) in the same filled-tint
 * grammar as the compiler/level pills: a 10%-opacity background tint with
 * full-strength text. Hue is never the only cue: every badge carries its
 * label from `COMPILATION_TIMELINE_EVENT_TYPE_LABELS`.
 */

export type CompilationTimelineEventBadge = {
    className: string;
    label: string;
    title: string;
};

const TITLES: Record<CompilationTimelineEventType, string> = {
    [CompilationTimelineEventType.QUEUE]: 'Queued — compilation task entered the compilation queue',
    [CompilationTimelineEventType.NMETHOD]: 'NMethod emitted — native code emitted for the compilation',
};

const EVENT_CLASSES: Record<CompilationTimelineEventType, string> = {
    [CompilationTimelineEventType.QUEUE]: 'bg-timeline-event-queue/10 text-timeline-event-queue',
    [CompilationTimelineEventType.NMETHOD]: 'bg-timeline-event-nmethod/10 text-timeline-event-nmethod',
};

/** Pill classes + label for one compilation timeline event type. */
export function compilationTimelineEventBadge(
    type: CompilationTimelineEventType,
): CompilationTimelineEventBadge {
    return {
        className: EVENT_CLASSES[type],
        label: COMPILATION_TIMELINE_EVENT_TYPE_LABELS[type],
        title: TITLES[type],
    };
}
