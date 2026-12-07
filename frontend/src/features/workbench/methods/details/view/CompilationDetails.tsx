import type {ReactNode} from 'react';
import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {formatBytes, formatCount, formatLogSeconds} from '@/lib/format.ts';
import {cn} from 'cn';
import {outcome} from '../model/compilationOutcome.ts';

type CompilationDetailsProps = {
    compilation: CompilationTimelineEntry;
};

type DetailField = {
    label: string;
    value: ReactNode;
};

const OUTCOME_TEXT_CLASS = {
    Installed: 'text-success',
    Failed: 'text-destructive',
    Stale: 'text-compiler-stale',
    Unknown: 'text-muted-foreground',
} as const;

const OUTCOME_DOT_CLASS = {
    Installed: 'bg-success',
    Failed: 'bg-destructive',
    Stale: 'bg-compiler-stale',
    Unknown: 'bg-muted-foreground',
} as const;

function OutcomeValue({compilation}: CompilationDetailsProps) {
    const currentOutcome = outcome(compilation);

    return (
        <span className={cn('inline-flex items-center gap-1.5', OUTCOME_TEXT_CLASS[currentOutcome])}>
            <i className={cn('size-1.5 rounded-full', OUTCOME_DOT_CLASS[currentOutcome])}/>
            {currentOutcome}
        </span>
    );
}

function DetailGroup({title, fields}: { title: string; fields: DetailField[] }) {
    if (fields.length === 0) return null;

    return (
        <div className="min-w-0">
            <h3 className="mb-3 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                {title}
            </h3>

            <dl className="space-y-3">
                {fields.map(({label, value}) => (
                    <div key={label} className="flex min-w-0 items-start justify-between gap-3">
                        <dt className="shrink-0 text-xs text-muted-foreground">
                            {label}
                        </dt>
                        <dd className="min-w-0 text-right font-mono text-sm font-medium wrap-break-word">
                            {value}
                        </dd>
                    </div>
                ))}
            </dl>
        </div>
    );
}

export function CompilationDetails({compilation}: CompilationDetailsProps) {
    const compiler = compilation.compiler ? classificationBadge(compilation.compiler, null) : null;
    const kind = compilation.compilationKind ? kindBadge(compilation.compilationKind, compilation.compiler) : null;
    const level = compilation.level ? levelBadge(compilation.level) : null;

    const timingFields: DetailField[] = [
        ...(compilation.queuedSeconds === null
            ? []
            : [{label: 'Queued time', value: formatLogSeconds(compilation.queuedSeconds)}]),
        ...(compilation.compileStartSeconds === null
            ? []
            : [{label: 'Compilation start', value: formatLogSeconds(compilation.compileStartSeconds)}]),
        ...(compilation.methodEmitSeconds === null
            ? []
            : [{label: 'Method emission', value: formatLogSeconds(compilation.methodEmitSeconds)}]),
    ];

    const outputFields: DetailField[] = [
        ...(compilation.iicount === null
            ? []
            : [{label: 'iicount', value: formatCount(compilation.iicount)}]),
        ...(compilation.nativeSize === null
            ? []
            : [{label: 'Native size', value: formatBytes(compilation.nativeSize)}]),
        ...(compilation.failureReason === null
            ? []
            : [{
                label: 'Failure reason',
                value: <span className="text-destructive">{compilation.failureReason}</span>
            }]),
    ];


    return (
        <section className="mt-4 border-t border-border pt-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                    <h2 className="text-sm font-semibold tracking-tight">
                        Compilation details
                    </h2>
                    <p className="mt-0.5 text-xs text-muted-foreground">
                        Selected compilation event
                    </p>
                </div>

                <OutcomeValue compilation={compilation}/>
            </div>

            <div className="mt-3 flex flex-wrap items-center gap-2">
                {compilation.compileId !== null && (
                    <span className="font-mono text-lg font-semibold">
                        #{compilation.compileId}
                    </span>
                )}

                {compiler && (
                    <Badge variant="ghost" className={compiler.className}>
                        {compiler.label}
                    </Badge>
                )}

                {level && (
                    <Badge variant="ghost" className={level.className}>
                        {level.label}
                    </Badge>
                )}

                {kind && (
                    <Badge variant="outline">
                        {kind.label}
                    </Badge>
                )}
            </div>

            <div className="mt-4 grid gap-5 border-t border-border/70 pt-4 md:grid-cols-3">
                <DetailGroup title="Compilation" fields={[
                    {label: 'Stale', value: compilation.stale ? 'Yes' : 'No'},
                ]}/>

                <DetailGroup title="Timing" fields={timingFields}/>

                <DetailGroup title="Compilation Output" fields={outputFields}/>
            </div>
        </section>
    );

}
