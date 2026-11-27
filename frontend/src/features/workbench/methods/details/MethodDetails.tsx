import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationTimelineEntry, CompiledMethodInfo} from '@/lib/api/types.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {formatBytes, formatCount, formatLogSeconds} from '@/lib/format.ts';

type MethodDetailsProps = {
    method: CompiledMethodInfo;
};

const eventTimes = (entry: CompilationTimelineEntry) =>
    [entry.queuedSeconds, entry.compileStartSeconds, entry.methodEmitSeconds]
        .filter((time): time is number => time !== null);

function signature(method: CompiledMethodInfo): string {
    return `${method.signature ? `${method.signature}.` : ''}${method.methodName}(${(method.paramTypeNames ?? []).join(', ')})`;
}

function outcome(entry: CompilationTimelineEntry): 'Installed' | 'Failed' | 'Unknown' {
    if (entry.failed) return 'Failed';
    if (entry.methodEmitSeconds !== null) return 'Installed';
    return 'Unknown';
}

function timestamp(seconds: number | null): string {
    return seconds === null ? '—' : formatLogSeconds(seconds);
}

export function MethodDetails({method}: MethodDetailsProps) {
    return (
        <div className="flex flex-col gap-4">
            <section className="rounded-lg bg-card p-4 text-card-foreground">
                <div className="flex flex-wrap items-start justify-between gap-4">
                    <div className="min-w-0">
                        <h1 className="text-xl font-semibold">Method Details</h1>
                        <p className="mt-1 break-all font-mono text-sm text-muted-foreground">{signature(method)}</p>
                    </div>
                </div>
            </section>

            <CompilationTimeline method={method}/>
            <AttemptsTable entries={method.compilationTimelineEntries}/>
        </div>
    );
}

function CompilationTimeline({method}: { method: CompiledMethodInfo }) {
    const entries = method.compilationTimelineEntries;
    const allTimes = entries.flatMap(eventTimes);
    const timeStart = allTimes.length ? Math.min(...allTimes) : 0;
    const timeEnd = allTimes.length ? Math.max(...allTimes) : 0;
    const padding = Math.max((timeEnd - timeStart) * 0.05, 0.001);
    const windowStart = timeStart - padding;
    const windowEnd = timeEnd + padding;
    const scale = windowEnd - windowStart;
    const position = (time: number) => `${Math.min(100, Math.max(0, (time - windowStart) / scale * 100))}%`;
    const ticks = Array.from({length: 6}, (_, index) => windowStart + scale * index / 5);

    return (
        <section aria-label="Method compilation timeline" className="rounded-lg bg-card p-4">
            <div className="mb-4">
                <h2 className="font-semibold">Method compilation timeline</h2>
                <p className="mt-1 text-xs text-muted-foreground">
                    One row per compilation attempt, scaled to this method&apos;s compilation window in elapsed log
                    time.
                </p>
            </div>

            {entries.length === 0 ? (
                <p className="text-sm text-muted-foreground">No compilation attempts were recorded for this method.</p>
            ) : allTimes.length === 0 ? (
                <p className="text-sm text-muted-foreground">No compilation timestamps are available.</p>
            ) : (
                <>
                    <TimelineLegend/>

                    <div className="overflow-x-auto">
                        <div className="min-w-180">
                            <div className="grid grid-cols-[13rem_minmax(0,1fr)] items-end gap-3">
                                <div className="pb-2 text-xs text-muted-foreground">Compile attempt</div>
                                <div className="relative h-8 border-b text-xs text-muted-foreground">
                                    {ticks.map((tick, index) => (
                                        <span
                                            key={index}
                                            className="absolute bottom-1 -translate-x-1/2 whitespace-nowrap"
                                            style={{left: `${index * 20}%`}}
                                        >
                                            {formatLogSeconds(tick)}
                                        </span>
                                    ))}
                                </div>
                            </div>

                            <div className="grid grid-cols-[13rem_minmax(0,1fr)] gap-3">
                                <div>
                                    {entries.map((entry, index) => (
                                        <AttemptTimelineLabel key={`${entry.compileId ?? index}-label`} entry={entry}
                                                              index={index}/>
                                    ))}
                                </div>
                                <div>
                                    {entries.map((entry, index) => (
                                        <AttemptTimelineTrack
                                            key={`${entry.compileId ?? index}-track`}
                                            entry={entry}
                                            position={position}
                                            scale={scale}
                                        />
                                    ))}
                                </div>
                            </div>
                        </div>
                    </div>

                    <p className="mt-3 text-xs text-muted-foreground">
                        Elapsed log time (seconds) within this method&apos;s compilation window. Markers appear only
                        when the endpoint records that timestamp.
                    </p>
                </>
            )}
        </section>
    );
}

function TimelineLegend() {
    const legend = [
        {label: 'Queued', className: 'bg-muted-foreground'},
        {label: 'Task start', className: 'bg-primary'},
        {label: 'nmethod emitted', className: 'bg-success'},
        {label: 'Failed', className: 'bg-destructive'},
        {label: 'Queue wait', className: 'h-1 w-3 rounded bg-muted-foreground/50'},
        {label: 'Compilation execution', className: 'h-1 w-3 rounded bg-primary/50'},
    ];

    return (
        <div aria-label="Timeline legend" className="mb-4 flex flex-wrap gap-x-4 gap-y-2 text-xs text-muted-foreground">
            {legend.map(item => (
                <span key={item.label} className="inline-flex items-center gap-1.5">
                    <i aria-hidden="true" className={`size-2 rounded-full ${item.className}`}/>
                    {item.label}
                </span>
            ))}
        </div>
    );
}

function AttemptTimelineLabel({entry, index}: { entry: CompilationTimelineEntry; index: number }) {
    const compiler = entry.compiler ? classificationBadge(entry.compiler, null) : null;
    const level = entry.level ? levelBadge(entry.level) : null;
    const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
    const currentOutcome = outcome(entry);

    return (
        <div className="flex h-14 flex-col justify-center overflow-hidden border-b pr-2">
            <div className="flex flex-wrap items-center gap-1.5">
                <span
                    className="font-mono text-xs font-medium">{entry.compileId === null ? `Attempt ${index + 1}` : `#${entry.compileId}`}</span>
                {compiler && <Badge variant="ghost" className={compiler.className}>{compiler.label}</Badge>}
                {level && <Badge variant="ghost" className={level.className}>{level.label}</Badge>}
                {entry.stale && <Badge variant="ghost" className="bg-warning/10 text-warning">Stale</Badge>}
            </div>
            <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
                <span>{kind?.label ?? 'Unknown kind'}</span>
                <span
                    className={currentOutcome === 'Failed' ? 'text-destructive' : currentOutcome === 'Installed' ? 'text-success' : ''}>
                    {currentOutcome}
                </span>
            </div>
        </div>
    );
}

function AttemptTimelineTrack({
                                  entry,
                                  position,
                                  scale,
                              }: {
    entry: CompilationTimelineEntry;
    position: (time: number) => string;
    scale: number;
}) {
    const queue = entry.queuedSeconds;
    const start = entry.compileStartSeconds;
    const emitted = entry.methodEmitSeconds;

    return (
        <div className="relative h-14 border-b">
            {queue !== null && start !== null && start >= queue && (
                <span
                    title={`Queue wait: ${formatLogSeconds(start - queue)}`}
                    className="absolute top-1/2 z-10 h-1 -translate-y-1/2 rounded bg-muted-foreground/50"
                    style={{left: position(queue), width: `${Math.max((start - queue) / scale * 100, 0.3)}%`}}
                />
            )}
            {start !== null && emitted !== null && emitted >= start && (
                <span
                    title={`Compilation: ${formatLogSeconds(emitted - start)}`}
                    className={`absolute top-1/2 z-10 h-1 -translate-y-1/2 rounded ${entry.failed ? 'bg-destructive/50' : 'bg-primary/50'}`}
                    style={{left: position(start), width: `${Math.max((emitted - start) / scale * 100, 0.3)}%`}}
                />
            )}
            {queue !== null &&
                <span title={`Queued at ${formatLogSeconds(queue)}`} aria-label={`Queued at ${formatLogSeconds(queue)}`}
                      className="absolute top-1/2 z-10 size-2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-muted-foreground ring-2 ring-card"
                      style={{left: position(queue)}}/>}
            {start !== null && <span title={`Task started at ${formatLogSeconds(start)}`}
                                     aria-label={`Task started at ${formatLogSeconds(start)}`}
                                     className="absolute top-1/2 z-10 size-2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-primary ring-2 ring-card"
                                     style={{left: position(start)}}/>}
            {emitted !== null && <span title={`nmethod emitted at ${formatLogSeconds(emitted)}`}
                                       aria-label={`nmethod emitted at ${formatLogSeconds(emitted)}`}
                                       className="absolute top-1/2 z-10 size-2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-success ring-2 ring-card"
                                       style={{left: position(emitted)}}/>}
            {entry.failed && emitted === null && start !== null &&
                <span title="Compilation failed" aria-label="Compilation failed"
                      className="absolute top-1/2 z-10 size-2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-destructive ring-2 ring-card"
                      style={{left: position(start)}}/>}
        </div>
    );
}

function AttemptsTable({entries}: { entries: CompilationTimelineEntry[] }) {
    return (
        <section aria-label="Compilation attempts" className="rounded-lg bg-card p-4">
            <div className="mb-4">
                <h2 className="font-semibold">Compilation attempts</h2>
                <p className="mt-1 text-xs text-muted-foreground">
                    Every field recorded by the method endpoint, in log order.
                </p>
            </div>

            <div className="overflow-x-auto">
                <table className="w-full min-w-225 text-left text-xs">
                    <thead>
                    <tr className="border-b text-muted-foreground">
                        <th scope="col" className="px-2 py-2 font-medium">Compile ID</th>
                        <th scope="col" className="px-2 py-2 font-medium">Compiler</th>
                        <th scope="col" className="px-2 py-2 font-medium">Kind</th>
                        <th scope="col" className="px-2 py-2 font-medium">Level</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Queued</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Task start</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Emitted</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">iicount</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Native size</th>
                        <th scope="col" className="px-2 py-2 font-medium">Outcome</th>
                    </tr>
                    </thead>
                    <tbody>
                    {entries.map((entry, index) => {
                        const compiler = entry.compiler ? classificationBadge(entry.compiler, null) : null;
                        const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
                        const level = entry.level ? levelBadge(entry.level) : null;
                        const currentOutcome = outcome(entry);
                        return (
                            <tr key={`${entry.compileId ?? index}-attempt`}
                                id={entry.compileId === null ? undefined : `attempt-${entry.compileId}`}
                                className="border-b last:border-0">
                                <td className="px-2 py-2 font-mono">{entry.compileId === null ? '—' : `#${entry.compileId}`}</td>
                                <td className="px-2 py-2">
                                    {compiler &&
                                        <Badge variant="ghost" className={compiler.className}>{compiler.label}</Badge>}
                                </td>
                                <td className="px-2 py-2">{kind?.label ?? '—'}</td>
                                <td className="px-2 py-2">
                                    {level && <Badge variant="ghost" className={level.className}>{level.label}</Badge>}
                                </td>
                                <td className="px-2 py-2 text-right font-mono">{timestamp(entry.queuedSeconds)}</td>
                                <td className="px-2 py-2 text-right font-mono">{timestamp(entry.compileStartSeconds)}</td>
                                <td className="px-2 py-2 text-right font-mono">{timestamp(entry.methodEmitSeconds)}</td>
                                <td className="px-2 py-2 text-right font-mono">{entry.iicount === null ? '—' : formatCount(entry.iicount)}</td>
                                <td className="px-2 py-2 text-right font-mono">{entry.nativeSize === null ? '—' : formatBytes(entry.nativeSize)}</td>
                                <td className="px-2 py-2">
                                        <span
                                            className={currentOutcome === 'Failed' ? 'text-destructive' : currentOutcome === 'Installed' ? 'text-success' : 'text-muted-foreground'}>
                                            {currentOutcome}
                                        </span>
                                    {entry.stale && <Badge variant="ghost"
                                                           className="ml-1.5 bg-warning/10 text-warning">Stale</Badge>}
                                    {entry.failureReason &&
                                        <span className="mt-1 block text-destructive">{entry.failureReason}</span>}
                                </td>
                            </tr>
                        );
                    })}
                    {entries.length === 0 && (
                        <tr>
                            <td colSpan={10} className="px-2 py-4 text-center text-muted-foreground">No compilation
                                attempts were recorded.
                            </td>
                        </tr>
                    )}
                    </tbody>
                </table>
            </div>
        </section>
    );
}
