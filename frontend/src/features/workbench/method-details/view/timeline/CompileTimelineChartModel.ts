import type {Attempt} from '@/features/workbench/method-details/view/timeline/types.ts';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {getCompilationKind, getCompilationLevel, getCompiler} from '@/lib/compilation-metadata.ts';
import {kindBadge, visibleCompilerBadge} from '@/lib/colors/compiler-colors.ts';
import {TIMELINE_FAILED_BAR_COLOR, type TimelineColor, timelineExecutionColor} from '@/lib/colors/timeline-colors.ts';
import {levelBadge} from "@/lib/badge/level-badge.ts";
import {levelToken} from "@/lib/colors/level-color.ts";

export type Outcome = 'installed' | 'failed' | 'unknown';

export interface TimelineRowModel {
    key: string;
    compileId: string | null;
    compilerLabel: string | null;
    compilerToken: string | null;
    levelLabel: string | null;
    levelToken: string | null;
    kindLabel: string | null;
    outcome: Outcome;
    failureReason: string | null;
    queueStart: number | null;
    queueEnd: number | null;
    compileStart: number | null;
    compileEnd: number | null;
    outcomeAt: number | null;
    fallbackAt: number | null;
    execPaint: TimelineColor;
}

export function validMillis(value: number | null): number | null {
    return value !== null && Number.isFinite(value) && value >= 0 ? value : null;
}

export function queuedMillis(entry: CompilationTimelineEntry): number | null {
    return entry.queued?.stampMillis ?? null;
}

export function compileStartMillis(entry: CompilationTimelineEntry): number | null {
    return entry.task?.stampMillis ?? null;
}

export function methodEmitMillis(entry: CompilationTimelineEntry): number | null {
    return entry.nmethod?.stampMillis ?? null;
}

export function taskDoneMillis(entry: CompilationTimelineEntry): number | null {
    return entry.taskDone?.stampMillis ?? null;
}

export function computeDomainMax(entries: CompilationTimelineEntry[]): number {
    return entries
        .flatMap(entry => [queuedMillis(entry), compileStartMillis(entry), methodEmitMillis(entry)])
        .reduce<number>((max, value) => {
            const millis = validMillis(value);
            return millis !== null && millis > max ? millis : max;
        }, 0);
}

function buildRowModel({key, entry}: Attempt): TimelineRowModel {
    const queuedAt = validMillis(queuedMillis(entry));
    const startedAt = validMillis(compileStartMillis(entry));
    const emittedAt = validMillis(methodEmitMillis(entry));
    const taskDoneAt = validMillis(taskDoneMillis(entry));

    const hasQueue = queuedAt !== null && startedAt !== null && startedAt >= queuedAt;
    const hasCompile = startedAt !== null && emittedAt !== null && emittedAt >= startedAt;

    const outcome: Outcome = entry.taskFailed ? 'failed' : entry.installed ? 'installed' : 'unknown';
    const outcomeAt = outcome === 'failed'
        ? taskDoneAt
        : outcome === 'installed'
            ? emittedAt
            : null;

    const fallbackAt = !hasQueue && !hasCompile && outcomeAt === null
        ? (queuedAt ?? startedAt ?? emittedAt)
        : null;

    const compiler = getCompiler(entry);
    const kind = getCompilationKind(entry);
    const level = getCompilationLevel(entry);

    const compilerBadge = visibleCompilerBadge(entry);
    const levelLabelBadge = level ? levelBadge(level) : null;
    const kindLabelBadge = kind ? kindBadge(kind, compiler) : null;
    const execPaint = entry.taskFailed
        ? TIMELINE_FAILED_BAR_COLOR
        : timelineExecutionColor(compiler, kind);

    return {
        key,
        compileId: entry.compileId,
        compilerLabel: compilerBadge?.label ?? null,
        compilerToken: timelineExecutionColor(compiler, null).token,
        levelLabel: levelLabelBadge?.label ?? null,
        levelToken: levelToken(level),
        kindLabel: kindLabelBadge?.label ?? null,
        outcome,
        failureReason: entry.failureReason,
        queueStart: hasQueue ? queuedAt : null,
        queueEnd: hasQueue ? startedAt : null,
        compileStart: hasCompile ? startedAt : null,
        compileEnd: hasCompile ? emittedAt : null,
        outcomeAt,
        fallbackAt,
        execPaint,
    };
}

export function buildRowModels(data: readonly Attempt[]): TimelineRowModel[] {
    return data.map(buildRowModel);
}
