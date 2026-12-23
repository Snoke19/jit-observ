/**
 * Central styling for Compilation Details lifecycle stages.
 *
 * Stage color is a lifecycle dimension, independent of compiler identity
 * (`compiler-colors.ts`) and compilation level (`level-colors.ts`). Each
 * stage reuses an existing token:
 * - Queued: the timeline QUEUE event color (blue).
 * - Task: neutral foreground/muted/border — the compilation process itself.
 * - Nmethod: the timeline NMETHOD event color (teal).
 * - Task Done: the semantic success (green) or destructive (red) token,
 *   according to the actual compilation outcome.
 * - Absent: muted dashed placeholder.
 *
 * No new color tokens are introduced; the attribute content stays neutral.
 */

export type LifecycleStageKey = 'queued' | 'task' | 'nmethod' | 'taskDone';
export type LifecycleStageStatus = 'present' | 'failed' | 'absent';

export type LifecycleStageStyle = {
    /** Stage indicator dot fill. */
    dot: string;
    /** Stage title text color. */
    title: string;
    /** Subtle top-edge accent on the neutral content card. */
    cardAccent: string;
};

const ABSENT_STYLE: LifecycleStageStyle = {
    dot: 'bg-muted-foreground/25',
    title: 'text-muted-foreground/60',
    cardAccent: '',
};

const FAILED_STYLE: LifecycleStageStyle = {
    dot: 'bg-destructive',
    title: 'text-destructive',
    cardAccent: 'border-t-destructive/60',
};

const PRESENT_STYLES: Record<LifecycleStageKey, LifecycleStageStyle> = {
    queued: {
        dot: 'bg-timeline-event-queue',
        title: 'text-timeline-event-queue',
        cardAccent: 'border-t-timeline-event-queue/60',
    },
    task: {
        dot: 'bg-foreground/70',
        title: 'text-foreground',
        cardAccent: 'border-t-border',
    },
    nmethod: {
        dot: 'bg-timeline-event-nmethod',
        title: 'text-timeline-event-nmethod',
        cardAccent: 'border-t-timeline-event-nmethod/60',
    },
    taskDone: {
        dot: 'bg-success',
        title: 'text-success',
        cardAccent: 'border-t-success/60',
    },
};

export function lifecycleStageStyle(
    key: LifecycleStageKey,
    status: LifecycleStageStatus,
): LifecycleStageStyle {
    if (status === 'absent') return ABSENT_STYLE;
    if (status === 'failed') return FAILED_STYLE;
    return PRESENT_STYLES[key];
}
