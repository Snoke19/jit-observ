import {type ReactNode, useState} from 'react';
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

type StageGroup = {
    key: string;
    title: string;
    fields: DetailField[];
};

type StageCardProps = {
    title: string;
    fields: DetailField[];
    hoveredLabel: string | null;
    onHoverLabel: (label: string | null) => void;
}

// Helper to format raw JIT values beautifully
function formatValue(value: string): ReactNode {
    // 1. Hex values (Pointers / Offsets)
    if (/^0x[0-9a-fA-F]+$/i.test(value)) {
        // Shorten long zero-padded hex (e.g., 0x00000013 -> 0x13) for readability
        const shortened = value.replace(/^0x0+/, '0x');
        return (
            <span
                className="text-amber-500/90 cursor-pointer hover:underline decoration-dashed underline-offset-2"
                title={`Click to copy: ${value}`} // Optional: Add actual copy logic on click
                onClick={() => navigator.clipboard.writeText(value)}
            >
                {shortened}
            </span>
        );
    }

    // 2. Large Numbers (Counts / Sizes)
    if (/^\d+$/.test(value) && value.length > 3) {
        return new Intl.NumberFormat('en-US').format(Number(value));
    }

    // 3. Default
    return value;
}

function StageCard({title, fields, hoveredLabel, onHoverLabel}: StageCardProps) {
    if (fields.length === 0) return null;

    return (
        <section className="flex min-w-0 flex-col rounded-lg border border-border/70 bg-muted/10 p-3 h-fit">
            <h3 className="mb-2.5 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                {title}
            </h3>
            <dl className="space-y-1">
                {fields.map(({label, value}) => (
                    <div key={label}
                         onMouseEnter={() => onHoverLabel(label)}
                         onMouseLeave={() => onHoverLabel(null)}
                         className={cn(
                             'flex min-w-0 items-baseline justify-between gap-3 rounded px-1.5 py-1 transition-colors',
                             // Dim non-hovered rows when something is hovered elsewhere
                             hoveredLabel && label !== hoveredLabel ? 'opacity-40' : 'opacity-100',
                             label === hoveredLabel ? 'bg-primary/10 ring-1 ring-inset ring-primary/30' : '',
                         )}
                    >
                        <dt className="shrink-0 font-mono text-[11px] text-muted-foreground">
                            {label}
                        </dt>
                        <dd className="min-w-0 text-right font-mono text-xs font-medium wrap-break-word text-foreground">
                            {formatValue(String(value))}
                        </dd>
                    </div>
                ))}
            </dl>
        </section>
    );
}

type StageCardsGridProp = {
    stageGroups: StageGroup[]
}

function StageCardsGrid({stageGroups}: StageCardsGridProp) {
    const [hoveredLabel, setHoveredLabel] = useState<string | null>(null);

    if (stageGroups.length === 0) return null;

    return (
        // Use auto-cols-fr to allow columns to grow based on content (Masonry-style)
        <div className="mt-3.5 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4 items-start">
            {stageGroups.map(group => (
                <StageCard key={group.key}
                           title={group.title}
                           fields={group.fields}
                           hoveredLabel={hoveredLabel}
                           onHoverLabel={setHoveredLabel}
                />
            ))}
        </div>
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
                        'flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-medium ring-1 ring-inset',
                        stage.present
                            ? 'bg-primary/5 text-foreground ring-primary/20'
                            : 'bg-muted/10 text-muted-foreground/60 ring-border/60',
                    )}>
                        <span className={cn(
                            "size-1.5 rounded-full",
                            stage.present ? "bg-primary" : "bg-muted-foreground/30"
                        )}/>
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
    return Object.entries(stage.attributes)
        // Sort keys alphabetically to make comparisons easier
        .sort(([a], [b]) => a.localeCompare(b))
        .map(([label, value]) => ({label, value}));
}

export function CompilationDetails({compilation}: CompilationDetailsProps) {
    const compilerValue = compilerOf(compilation);
    const compilationKind = compilationKindOf(compilation);
    const compiler = compilerValue ? classificationBadge(compilerValue, null) : null;
    const kind = compilationKind ? kindBadge(compilationKind, compilerValue) : null;
    const levelValue = levelOf(compilation);
    const level = levelValue ? levelBadge(levelValue) : null;

    // 1. FIXED ORDER: Matches the logical JIT flow
    const stageGroups: StageGroup[] = [
        {key: 'queued', title: 'Queued', fields: stageFields(compilation.queued)},
        {key: 'task', title: 'Task', fields: stageFields(compilation.task)},
        {key: 'taskDone', title: 'Task Done', fields: stageFields(compilation.taskDone)},
        {key: 'nmethod', title: 'Nmethod', fields: stageFields(compilation.nmethod)},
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
                <div className="mt-4 overflow-x-auto pb-1">
                    <StageTimeline stages={timelineStages}/>
                </div>
            )}

            <StageCardsGrid stageGroups={stageGroups}/>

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
