import type {CompilationTimelineEntry} from "@/lib/api/types.ts";
import {validSeconds} from "@/features/workbench/methods/details/hooks/intervalGeometry.ts";
import {format} from "d3";

const formatDuration = format('.6~g');

function formatSeconds(value: number): string {
    return value < 1 ? `${formatDuration(value * 1000)} ms` : `${formatDuration(value)} s`;
}

/** Tooltip text uses the event timestamps directly, not the bars' minimum display widths. */
export function attemptTooltip(entry: CompilationTimelineEntry): string | undefined {
    const queued = validSeconds(entry.queuedSeconds);
    const start = validSeconds(entry.compileStartSeconds);
    const emit = validSeconds(entry.methodEmitSeconds);
    const lines = [
        `Compilation: ${entry.compileId ?? 'unknown'}`,
        `Native method emitted: ${entry.emitted ? 'yes' : 'no'}`,
        ...(entry.compiler ? [`Compiler: ${entry.compiler}`] : []),
        ...(entry.level ? [`Compilation level: ${entry.level}`] : []),
        ...(entry.compilationKind ? [`Compilation kind: ${entry.compilationKind}`] : []),
        ...(queued !== null ? [`Queued at: ${formatSeconds(queued)}`] : []),
        ...(start !== null ? [`Compile start: ${formatSeconds(start)}`] : []),
        ...(emit !== null ? [`Method emit: ${formatSeconds(emit)}`] : []),
        ...(queued !== null && start !== null && start >= queued
            ? [`Queue wait: ${formatSeconds(start - queued)}`] : []),
        ...(start !== null && emit !== null && emit >= start
            ? [`Compilation duration: ${formatSeconds(emit - start)}`] : []),
    ];
    if (entry.failed) lines.push(`Failed${entry.failureReason ? `: ${entry.failureReason}` : ''}`);
    if (entry.stale) lines.push('Stale compilation');
    return lines.length > 0 ? lines.join('\n') : undefined;
}