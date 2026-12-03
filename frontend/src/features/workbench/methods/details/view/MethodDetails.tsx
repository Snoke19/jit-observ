import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationTimelineEntry, CompiledMethodInfo} from '@/lib/api/types.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {formatBytes, formatCount, formatLogSeconds} from '@/lib/format.ts';
import {outcome} from '../compilationOutcome.ts';
import MethodTimeline from './timeline/MethodTimeline.tsx';

type MethodDetailsProps = {
    method: CompiledMethodInfo;
};

function signature(method: CompiledMethodInfo): string {
    return `${method.signature ? `${method.signature}.` : ''}${method.methodName}(${method.paramTypeNames?.join(', ') ?? ''})`;
}

function timestamp(seconds: number | null): string {
    return seconds === null ? '—' : formatLogSeconds(seconds);
}

export function MethodDetails({method}: MethodDetailsProps) {
    const entries = method.compilationTimelineEntries;

    return (
        <div className="flex flex-col gap-4">
            <section className="rounded-lg bg-card p-4 text-card-foreground">
                <div className="flex flex-wrap items-start justify-between gap-4">
                    <div className="min-w-0">
                        <h1 className="text-xl font-semibold">Method Details</h1>
                        <p className="mt-1 break-all font-mono text-sm text-muted-foreground">{signature(method)}</p>
                        <dl className="mt-3 grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
                            <div>
                                <dt className="text-xs text-muted-foreground">Method name</dt>
                                <dd className="font-mono">{method.methodName}</dd>
                            </div>
                            <div>
                                <dt className="text-xs text-muted-foreground">Class signature</dt>
                                <dd className="break-all font-mono">{method.signature ?? '—'}</dd>
                            </div>
                            <div>
                                <dt className="text-xs text-muted-foreground">Return type</dt>
                                <dd className="font-mono">{method.returnTypeName ?? '—'}</dd>
                            </div>
                            <div>
                                <dt className="text-xs text-muted-foreground">Parameter types</dt>
                                <dd className="font-mono">
                                    {method.paramTypeNames === null
                                        ? '—'
                                        : method.paramTypeNames.length === 0
                                            ? 'None'
                                            : method.paramTypeNames.join(', ')}
                                </dd>
                            </div>
                        </dl>
                    </div>
                </div>
            </section>

            <MethodTimeline key={method.id} entries={entries}/>
            <AttemptsTable entries={entries}/>
        </div>
    );
}

function AttemptsTable({entries}: { entries: CompilationTimelineEntry[] }) {
    return (
        <section aria-label="Compilation attempts"
                 className="rounded-[14px] border border-border bg-card p-5 text-card-foreground">
            <div>
                <h2 className="text-[14.5px] font-semibold tracking-tight">Compilation attempts</h2>
                <p className="mt-1 text-xs text-muted-foreground">
                    Every field recorded by the method endpoint, in log order.
                </p>
            </div>

            <div className="mt-4 overflow-x-auto rounded-[10px] border border-border">
                <table className="w-full min-w-225 text-left text-xs">
                    <thead>
                    <tr className="border-b border-border bg-muted/30 text-[10px] uppercase tracking-[0.11em] text-muted-foreground">
                        <th scope="col" className="px-2 py-2 font-medium">Compile ID</th>
                        <th scope="col" className="px-2 py-2 font-medium">Compiler</th>
                        <th scope="col" className="px-2 py-2 font-medium">Kind</th>
                        <th scope="col" className="px-2 py-2 font-medium">Level</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Queued</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Compilation start</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Method emission</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">iicount</th>
                        <th scope="col" className="px-2 py-2 text-right font-medium">Native size</th>
                        <th scope="col" className="px-2 py-2 font-medium">Outcome</th>
                        <th scope="col" className="px-2 py-2 font-medium">Stale status</th>
                        <th scope="col" className="px-2 py-2 font-medium">Failure reason</th>
                    </tr>
                    </thead>
                    <tbody>
                    {entries.map((entry, index) => {
                        const compiler = entry.compiler && !(entry.stale && entry.compiler === 'STALE_TASK')
                            ? classificationBadge(entry.compiler, null)
                            : null;
                        const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
                        const level = entry.level ? levelBadge(entry.level) : null;
                        const currentOutcome = outcome(entry);
                        return (
                            <tr key={`${entry.compileId ?? index}-attempt`}
                                id={entry.compileId === null ? undefined : `attempt-${entry.compileId}`}
                                className="border-b last:border-0">
                                <td className="px-2 py-2 font-mono">{entry.compileId === null ? '—' : `#${entry.compileId}`}</td>
                                <td className="px-2 py-2">
                                    {compiler
                                        ? <Badge variant="ghost" className={compiler.className}>{compiler.label}</Badge>
                                        : '—'}
                                </td>
                                <td className="px-2 py-2">{kind?.label ?? '—'}</td>
                                <td className="px-2 py-2">
                                    {level
                                        ? <Badge variant="ghost" className={level.className}>{level.label}</Badge>
                                        : '—'}
                                </td>
                                <td className="px-2 py-2 text-right font-mono">{timestamp(entry.queuedSeconds)}</td>
                                <td className="px-2 py-2 text-right font-mono">{timestamp(entry.compileStartSeconds)}</td>
                                <td className="px-2 py-2 text-right font-mono">{timestamp(entry.methodEmitSeconds)}</td>
                                <td className="px-2 py-2 text-right font-mono">{entry.iicount === null ? '—' : formatCount(entry.iicount)}</td>
                                <td className="px-2 py-2 text-right font-mono">{entry.nativeSize === null ? '—' : formatBytes(entry.nativeSize)}</td>
                                <td className="px-2 py-2">
                                    <span className={`inline-flex items-center gap-1.5 ${currentOutcome === 'Failed'
                                        ? 'text-destructive'
                                        : currentOutcome === 'Installed' ? 'text-success'
                                            : currentOutcome === 'Stale' ? 'text-compiler-stale' : 'text-muted-foreground'}`}>
                                        {currentOutcome !== 'Unknown' && (
                                            <i
                                                aria-hidden="true"
                                                className={`size-1.5 rounded-full ${currentOutcome === 'Failed'
                                                    ? 'bg-destructive'
                                                    : currentOutcome === 'Installed' ? 'bg-success'
                                                        : 'bg-compiler-stale'}`}
                                            />
                                        )}
                                        {currentOutcome}
                                    </span>
                                </td>
                                <td className="px-2 py-2">{entry.stale ? 'Yes' : 'No'}</td>
                                <td className="px-2 py-2 text-destructive">{entry.failureReason ?? '—'}
                                </td>
                            </tr>
                        );
                    })}
                    {entries.length === 0 && (
                        <tr>
                            <td colSpan={12} className="px-2 py-4 text-center text-muted-foreground">No compilation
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
