import {type ReactNode, useState} from 'react';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {cn} from 'cn';

type CompilationDetailsProps = {
    compilation: CompilationTimelineEntry;
};

type DetailField = {
    label: string;
    value: ReactNode;
};

type Stage = {
    key: string;
    title: string;
    attributes?: Record<string, string>;
};

const STAGES: Array<{ key: string; title: string; pick: (c: CompilationTimelineEntry) => Stage['attributes'] }> = [
    {key: 'queued', title: 'Queued', pick: c => c.queued?.attributes},
    {key: 'task', title: 'Task', pick: c => c.task?.attributes},
    {key: 'nmethod', title: 'Nmethod', pick: c => c.nmethod?.attributes},
    {key: 'taskDone', title: 'Task Done', pick: c => c.taskDone?.attributes},
];

function toFields(attributes: Record<string, string>): DetailField[] {
    return Object.entries(attributes)
        .sort(([a], [b]) => a.localeCompare(b))
        .map(([label, value]) => ({label, value}));
}

export function CompilationDetails({compilation}: CompilationDetailsProps) {
    const [hoveredLabel, setHoveredLabel] = useState<string | null>(null);

    const stages = STAGES.map(({key, title, pick}) => {
        const attributes = pick(compilation);
        return {
            key,
            title,
            present: Boolean(attributes),
            fields: attributes ? toFields(attributes) : [],
        };
    });

    const stageGroups = stages.filter(s => s.fields.length > 0);

    return (
        <section className="mt-4 rounded-xl border border-border bg-background/50 p-4">
            <div className="border-b border-border/70 pb-3">
                <div className="flex items-baseline gap-3">
                    <h2 className="text-sm">Compilation details</h2>
                    {compilation.compileId !== null && <span>#{compilation.compileId}</span>}
                </div>
            </div>

            {stageGroups.length > 0 && (
                <div className="mt-4 overflow-x-auto pb-1">
                    <StageTimeline stages={stages}/>
                </div>
            )}

            {stageGroups.length > 0 && (
                <div className="mt-3.5 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4 items-start">
                    {stageGroups.map(group => (
                        <StageCard
                            key={group.key}
                            title={group.title}
                            fields={group.fields}
                            hoveredLabel={hoveredLabel}
                            onHoverLabel={setHoveredLabel}
                        />
                    ))}
                </div>
            )}

            {compilation.failureReason && (
                <div
                    className="mt-3.5 flex items-start gap-2 rounded-md border border-destructive/20 bg-destructive/5 px-3 py-2.5">
                    <span className="text-destructive">⚠</span>
                    <div>
                        <h3 className="text-xs text-destructive">Failure reason</h3>
                        <p className="mt-1 wrap-break-word text-xs text-destructive">
                            {compilation.failureReason}
                        </p>
                    </div>
                </div>
            )}
        </section>
    );
}

type StageCardProps = {
    title: string;
    fields: DetailField[];
    hoveredLabel: string | null;
    onHoverLabel: (label: string | null) => void;
};

function StageCard({title, fields, hoveredLabel, onHoverLabel}: StageCardProps) {
    return (
        <section className="rounded-lg border border-border/70 bg-muted/10 p-3 h-fit">
            <h3 className="mb-2.5 text-[11px] uppercase text-muted-foreground">{title}</h3>
            {fields.map(({label, value}) => {
                const isHovered = label === hoveredLabel;
                const isDimmed = hoveredLabel !== null && !isHovered;

                return (
                    <div
                        key={label}
                        onMouseEnter={() => onHoverLabel(label)}
                        onMouseLeave={() => onHoverLabel(null)}
                        className={cn(
                            'flex items-baseline justify-between gap-3 rounded px-1.5 py-1 transition-colors',
                            isDimmed && 'opacity-40',
                            isHovered && 'bg-primary/10 ring-1 ring-inset ring-primary/30',
                        )}
                    >
                        <dt className="text-[11px] text-muted-foreground">{label}</dt>
                        <dd className="min-w-0 text-right text-xs font-medium wrap-break-word text-foreground">
                            {value}
                        </dd>
                    </div>
                );
            })}
        </section>
    );
}

function StageTimeline({stages}: { stages: Array<{ key: string; label?: string; title: string; present: boolean }> }) {
    return (
        <ol className="flex items-center">
            {stages.map((stage, index) => (
                <li key={stage.key} className="flex items-center">
                    <div
                        className={cn(
                            'flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-medium ring-1 ring-inset',
                            stage.present
                                ? 'bg-primary/5 text-foreground ring-primary/20'
                                : 'bg-muted/10 text-muted-foreground/60 ring-border/60',
                        )}
                    >
                        <span
                            className={cn('size-1.5 rounded-full', stage.present ? 'bg-primary' : 'bg-muted-foreground/30')}/>
                        {stage.title}
                    </div>
                    {index < stages.length - 1 && <span className="mx-1.5 h-px w-5 bg-border"/>}
                </li>
            ))}
        </ol>
    );
}