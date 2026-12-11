import type {ReactNode} from 'react';
import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {compilationKindOf, compilerOf, levelOf} from '@/lib/compilation.ts';
import {cn} from 'cn';

type CompilationDetailsProps = {
    compilation: CompilationTimelineEntry;
};

type DetailField = {
    label: string;
    value: ReactNode;
};

type StageWithAttributes = { attributes?: Record<string, string> };

function StageCard({title, fields, active}: { title: string; fields: DetailField[]; active: boolean }) {
    if (fields.length === 0) return null;

    return (
        <section className={cn(
            'flex min-w-0 flex-col rounded-lg border p-3 transition-colors',
            active
                ? 'border-border bg-card shadow-sm'
                : 'border-border/50 bg-muted/10',
        )}>
            <div className="mb-2.5 flex items-center justify-between gap-2">
                <h3 className="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                    {title}
                </h3>
                <span className="font-mono text-[10px] text-muted-foreground/60">
                    {fields.length}
                </span>
            </div>

            <dl className="space-y-1.5">
                {fields.map(({label, value}) => (
                    <div
                        key={label}
                        className="flex min-w-0 items-baseline justify-between gap-3 rounded px-1.5 py-1 odd:bg-muted/20"
                    >
                        <dt className="shrink-0 font-mono text-[11px] text-muted-foreground">
                            {label}
                        </dt>
                        <dd className="min-w-0 text-right font-mono text-xs font-medium wrap-break-word text-foreground">
                            {value}
                        </dd>
                    </div>
                ))}
            </dl>
        </section>
    );
}

type TimelineStage = {
    key: string;
    label: string;
    present: boolean;
};

function StageTimeline({stages}: { stages: TimelineStage[] }) {
    return (
        <ol className="flex min-w-max items-center">
            {stages.map((stage, index) => (
                <li key={stage.key} className="flex items-center">
                    <div className={cn(
                        'rounded-full px-2.5 py-1 text-[11px] font-medium ring-1 ring-inset',
                        stage.present
                            ? 'bg-muted/30 text-foreground ring-border'
                            : 'bg-muted/10 text-muted-foreground/60 ring-border/60',
                    )}>
                        {stage.label}
                    </div>
                    {index < stages.length - 1 && (<span className="mx-1.5 h-px w-6 bg-border"/>)}
                </li>
            ))}
        </ol>
    );
}

function stageFields(stage: StageWithAttributes | null | undefined): DetailField[] {
    if (!stage?.attributes) return [];
    return Object.entries(stage.attributes).map(([label, value]) => ({label, value}));
}

export function CompilationDetails({compilation}: CompilationDetailsProps) {
    const compilerValue = compilerOf(compilation);
    const compilationKind = compilationKindOf(compilation);
    const compiler = compilerValue ? classificationBadge(compilerValue, null) : null;
    const kind = compilationKind ? kindBadge(compilationKind, compilerValue) : null;
    const levelValue = levelOf(compilation);
    const level = levelValue ? levelBadge(levelValue) : null;

    const stageGroups = [
        {key: 'queued', title: 'Queued', fields: stageFields(compilation.queued)},
        {key: 'task', title: 'Task', fields: stageFields(compilation.task)},
        {key: 'nmethod', title: 'Nmethod', fields: stageFields(compilation.nmethod)},
        {key: 'taskDone', title: 'Task Done', fields: stageFields(compilation.taskDone)},
    ].filter(group => group.fields.length > 0);

    const timelineStages: TimelineStage[] = [
        {key: 'queued', label: 'Queued', present: Boolean(compilation.queued?.attributes)},
        {key: 'task', label: 'Task', present: Boolean(compilation.task?.attributes)},
        {key: 'taskDone', label: 'Task Done', present: Boolean(compilation.taskDone?.attributes)},
        {key: 'nmethod', label: 'Nmethod', present: Boolean(compilation.nmethod?.attributes)},
    ];

    return (
        <section className="mt-4 rounded-xl border border-border bg-background/50 p-4">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border/70 pb-3">
                <div className="flex items-baseline gap-3">
                    <h2 className="text-sm font-semibold tracking-tight text-foreground">
                        Compilation details
                    </h2>
                    {compilation.compileId !== null && (
                        <span className="font-mono text-base font-semibold leading-none text-foreground">
                            #{compilation.compileId}
                        </span>
                    )}
                </div>

                <div className="flex flex-wrap items-center gap-1.5">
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
            </div>

            {stageGroups.length > 0 && (
                <div className="mt-3.5 overflow-x-auto pb-1">
                    <StageTimeline stages={timelineStages}/>
                </div>
            )}

            {stageGroups.length > 0 && (
                <div className="mt-3.5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                    {stageGroups.map(group => (
                        <StageCard
                            key={group.key}
                            title={group.title}
                            fields={group.fields}
                            active={timelineStages.find(s => s.key === group.key)?.present ?? false}
                        />
                    ))}
                </div>
            )}

            {compilation.failureReason && (
                <div
                    className="mt-3.5 flex items-start gap-2 rounded-md border border-destructive/20 bg-destructive/5 px-3 py-2.5">
                    <span className="mt-0.5 text-destructive">⚠</span>
                    <div>
                        <h3 className="text-xs font-semibold text-destructive">
                            Failure reason
                        </h3>
                        <p className="mt-1 wrap-break-word text-sm text-destructive/90">
                            {compilation.failureReason}
                        </p>
                    </div>
                </div>
            )}
        </section>
    );
}
