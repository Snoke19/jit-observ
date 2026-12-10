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

function StageCard({title, fields}: { title: string; fields: DetailField[] }) {
    if (fields.length === 0) return null;

    return (
        <section
            aria-label={title}
            className="flex min-w-0 flex-col rounded-md border border-border/70 bg-muted/20 p-3"
        >
            <h3 className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                {title}
            </h3>

            <dl className="space-y-2">
                {fields.map(({label, value}) => (
                    <div key={label} className="flex min-w-0 items-start justify-between gap-3">
                        <dt className="shrink-0 font-mono text-[11px] text-muted-foreground">
                            {label}
                        </dt>
                        <dd className="min-w-0 text-right font-mono text-xs font-medium wrap-break-word">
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
        <ol className="flex min-w-max items-center gap-2" aria-label="Compilation stage progression">
            {stages.map((stage, index) => (
                <li key={stage.key} className="flex items-center gap-2">
                    <span
                        className={cn(
                            'inline-flex items-center gap-1.5 rounded-full px-2.5 py-1',
                            'text-[11px] font-medium ring-1 ring-inset',
                            stage.present
                                ? 'bg-foreground/5 text-foreground ring-foreground/15'
                                : 'bg-muted/30 text-muted-foreground/70 ring-border',
                        )}
                    >
                        <i
                            aria-hidden="true"
                            className={cn(
                                'size-1.5 rounded-full',
                                stage.present ? 'bg-foreground' : 'bg-muted-foreground/50',
                            )}
                        />
                        {stage.label}
                    </span>

                    {index < stages.length - 1 && (
                        <span aria-hidden="true" className="text-muted-foreground/40">
                            →
                        </span>
                    )}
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
    const compiler = compilerValue
        ? classificationBadge(compilerValue, null)
        : null;

    const kind = compilationKind
        ? kindBadge(compilationKind, compilerValue)
        : null;

    const levelValue = levelOf(compilation);
    const level = levelValue ? levelBadge(levelValue) : null;

    const stageGroups = [
        {title: 'Queued', fields: stageFields(compilation.queued)},
        {title: 'Task', fields: stageFields(compilation.task)},
        {title: 'Task Done', fields: stageFields(compilation.taskDone)},
        {title: 'Nmethod', fields: stageFields(compilation.nmethod)},
    ].filter(group => group.fields.length > 0);

    const timelineStages: TimelineStage[] = [
        {key: 'queued', label: 'Queued', present: Boolean(compilation.queued?.attributes)},
        {key: 'task', label: 'Task', present: Boolean(compilation.task?.attributes)},
        {key: 'taskDone', label: 'Task Done', present: Boolean(compilation.taskDone?.attributes)},
        {key: 'nmethod', label: 'Nmethod', present: Boolean(compilation.nmethod?.attributes)},
    ];

    return (
        <section className="mt-4 border-t border-border pt-4">
            <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0">
                    <h2 className="text-sm font-semibold tracking-tight">
                        Compilation details
                    </h2>
                </div>
            </div>
            <div className="mt-3 flex flex-wrap items-center gap-x-3 gap-y-2">
                {compilation.compileId !== null && (
                    <span className="inline-flex items-baseline gap-1.5">
                        <span className="text-[11px] font-medium uppercase tracking-wider text-muted-foreground">
                            Compile
                        </span>
                        <span className="font-mono text-lg font-semibold leading-none">
                            #{compilation.compileId}
                        </span>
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

            {stageGroups.length > 0 && (
                <div className="mt-4 overflow-x-auto pb-1">
                    <StageTimeline stages={timelineStages}/>
                </div>
            )}

            {stageGroups.length > 0 && (
                <div className="mt-3 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                    {stageGroups.map(group => (
                        <StageCard key={group.title} title={group.title} fields={group.fields}/>
                    ))}
                </div>
            )}

            {compilation.failureReason && (
                <div className="mt-4 rounded-md border border-destructive/20 bg-destructive/5 px-3 py-2.5">
                    <h3 className="text-xs font-semibold text-destructive">
                        Failure reason
                    </h3>
                    <p className="mt-1 wrap-break-word text-sm text-destructive">
                        {compilation.failureReason}
                    </p>
                </div>
            )}
        </section>
    );
}
