import type {Attempt} from '@/features/workbench/methods/details/view/timeline/types.ts';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {compilationKindOf, compilerOf, levelOf} from '@/lib/compilation.ts';
import {kindBadge, visibleCompilerBadge} from '@/lib/colors/compiler-colors.ts';
import {levelBadge, levelToken} from '@/lib/colors/level-colors.ts';
import {TIMELINE_FAILED_BAR_COLOR, type TimelineColor, timelineExecutionColor} from '@/lib/colors/timeline-colors.ts';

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

export function validSeconds(value: number | null): number | null {
    return value !== null && Number.isFinite(value) && value >= 0 ? value : null;
}

export function queuedSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.queued?.stampSeconds ?? null;
}

export function compileStartSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.task?.stampSeconds ?? null;
}

export function methodEmitSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.nmethod?.stampSeconds ?? null;
}

export function taskDoneSeconds(entry: CompilationTimelineEntry): number | null {
    return entry.taskDone?.stampSeconds ?? null;
}

export function computeDomainMax(entries: CompilationTimelineEntry[]): number {
    return entries
        .flatMap(entry => [queuedSeconds(entry), compileStartSeconds(entry), methodEmitSeconds(entry)])
        .reduce<number>((max, value) => {
            const seconds = validSeconds(value);
            return seconds !== null && seconds > max ? seconds : max;
        }, 0);
}

function buildRowModel({key, entry}: Attempt): TimelineRowModel {
    const queuedAt = validSeconds(queuedSeconds(entry));
    const startedAt = validSeconds(compileStartSeconds(entry));
    const emittedAt = validSeconds(methodEmitSeconds(entry));
    const taskDoneAt = validSeconds(taskDoneSeconds(entry));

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

    const compiler = compilerOf(entry);
    const kind = compilationKindOf(entry);
    const level = levelOf(entry);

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