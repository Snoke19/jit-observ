import {Fragment, type ReactNode, useState} from 'react';
import {ArrowRight} from 'lucide-react';
import type {CompilationTimelineEntry, UncommonTrapInfo} from '@/lib/api/types.ts';
import {
    UNCOMMON_TRAP_ATTR_NAME_CLASS,
    UNCOMMON_TRAP_ATTR_VALUE_CLASS,
    UNCOMMON_TRAP_BCI_CLASS,
    UNCOMMON_TRAP_CARD_CLASS,
    UNCOMMON_TRAP_CARD_HOVER_CLASS,
    UNCOMMON_TRAP_COUNT_CLASS,
    UNCOMMON_TRAP_EMPTY_CLASS,
    UNCOMMON_TRAP_HEADER_CLASS,
    UNCOMMON_TRAP_INDEX_CLASS,
} from '@/lib/colors/uncommon-trap-colors.ts';
import {cn} from 'cn';

type CompilationDetailsProps = {
    compilation: CompilationTimelineEntry;
};

type DetailField = {
    label: string;
    value: ReactNode;
};

type StageStatus = 'present' | 'failed' | 'absent';

type Stage = {
    key: string;
    title: string;
    status: StageStatus;
    fields: DetailField[];
    emptyText: string;
};

type Outcome = 'installed' | 'failed' | 'unknown';

const STAGES: Array<{
    key: string;
    title: string;
    pick: (c: CompilationTimelineEntry) => Record<string, string> | undefined
}> = [
    {key: 'queued', title: 'Queued', pick: c => c.queued?.attributes},
    {key: 'task', title: 'Task', pick: c => c.task?.attributes},
    {key: 'nmethod', title: 'Nmethod', pick: c => c.nmethod?.attributes},
    {key: 'taskDone', title: 'Task Done', pick: c => c.taskDone?.attributes},
];

const OUTCOME_BADGE: Record<Outcome, { label: string; className: string }> = {
    installed: {label: 'Installed', className: 'bg-success/10 text-success'},
    failed: {label: 'Failed', className: 'bg-destructive/10 text-destructive'},
    unknown: {label: 'Unknown', className: 'bg-muted text-muted-foreground'},
};

const STAGE_DOT_CLASS: Record<StageStatus, string> = {
    present: 'bg-primary ring-primary/20',
    failed: 'bg-destructive ring-destructive/20',
    absent: 'bg-muted-foreground/20 ring-transparent',
};

const STAGE_TITLE_CLASS: Record<StageStatus, string> = {
    present: 'text-foreground',
    failed: 'text-destructive',
    absent: 'text-muted-foreground/60',
};

function toFields(attributes: Record<string, string>): DetailField[] {
    return Object.entries(attributes)
        .sort(([a], [b]) => a.localeCompare(b))
        .map(([label, value]) => ({label, value}));
}

function useHoveredLabel() {
    const [hoveredLabel, setHoveredLabel] = useState<string | null>(null);
    return {
        isHovered: (label: string) => label === hoveredLabel,
        isDimmed: (label: string) => hoveredLabel !== null && label !== hoveredLabel,
        onHoverLabel: setHoveredLabel,
    };
}

export function CompilationDetails({compilation}: CompilationDetailsProps) {
    const hover = useHoveredLabel();

    const stages: Stage[] = STAGES.map(({key, title, pick}) => {
        const attributes = pick(compilation);
        const fields = attributes ? toFields(attributes) : [];
        const failed = key === 'taskDone' && compilation.taskFailed && fields.length > 0;
        const status: StageStatus = failed ? 'failed' : fields.length > 0 ? 'present' : 'absent';
        const emptyText = key === 'nmethod' && compilation.taskFailed ? 'Not installed' : 'Not recorded';
        return {key, title, status, fields, emptyText};
    });

    const outcome: Outcome = compilation.taskFailed ? 'failed' : compilation.installed ? 'installed' : 'unknown';
    const hasAnyFields = stages.some(s => s.fields.length > 0);

    return (
        <section className="mt-4 rounded-xl border border-border bg-background/50 p-4">
            <CompilationDetailsHeader compileId={compilation.compileId} outcome={outcome}/>

            {compilation.failureReason && (
                <FailureReasonNotice reason={compilation.failureReason}/>
            )}

            {hasAnyFields && (
                <StagePipeline stages={stages} hover={hover}/>
            )}

            <UncommonTraps traps={compilation.task?.uncommonTraps ?? []}/>
        </section>
    );
}

function CompilationDetailsHeader({compileId, outcome}: { compileId: string | null; outcome: Outcome }) {
    const badge = OUTCOME_BADGE[outcome];
    return (
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border/70 pb-3">
            <div className="flex items-center gap-2">
                <h2 className="text-sm font-medium">Compilation details</h2>
                {compileId !== null && (
                    <span
                        className="rounded-md bg-muted px-1.5 py-0.5 font-mono text-xs tabular-nums text-muted-foreground">
                        #{compileId}
                    </span>
                )}
            </div>
            <span className={cn('rounded-full px-2 py-0.5 text-[11px] font-medium', badge.className)}>
                {badge.label}
            </span>
        </div>
    );
}

function FailureReasonNotice({reason}: { reason: string }) {
    return (
        <div
            className="mt-3 flex items-start gap-2 rounded-md border border-destructive/20 bg-destructive/5 px-3 py-2.5">
            <span className="text-destructive">⚠</span>
            <div>
                <h3 className="text-xs font-medium text-destructive">Failure reason</h3>
                <p className="mt-0.5 wrap-break-word text-xs text-destructive/90">{reason}</p>
            </div>
        </div>
    );
}

type StagePipelineProps = {
    stages: Stage[];
    hover: ReturnType<typeof useHoveredLabel>;
};

/**
 * HotSpot JIT compilation lifecycle: Queued -> Task -> Nmethod -> Task Done.
 * Nmethod is the emitted code; Task Done records the task outcome, so a failed
 * task marks Task Done as failed with no Nmethod.
 */
function StagePipeline({stages, hover}: StagePipelineProps) {
    return (
        <div className="mt-4 overflow-x-auto pb-1">
            <ol className="flex min-w-2xl items-stretch">
                {stages.map((stage, index) => (
                    <Fragment key={stage.key}>
                        <StageColumn stage={stage} hover={hover}/>
                        {index < stages.length - 1 && (
                            <StageConnector
                                active={stage.status !== 'absent' && stages[index + 1].status !== 'absent'}
                            />
                        )}
                    </Fragment>
                ))}
            </ol>
        </div>
    );
}

function StageConnector({active}: { active: boolean }) {
    return (
        <li aria-hidden className="flex h-5 w-5 shrink-0 items-center justify-center">
            <ArrowRight className={cn('size-3.5', active ? 'text-muted-foreground/70' : 'text-muted-foreground/30')}/>
        </li>
    );
}

function StageColumn({stage, hover}: { stage: Stage; hover: ReturnType<typeof useHoveredLabel> }) {
    return (
        <li className="flex min-w-0 flex-1 flex-col">
            <StageHeader stage={stage}/>
            <StageContent stage={stage} hover={hover}/>
        </li>
    );
}

function StageHeader({stage}: { stage: Stage }) {
    return (
        <div className="mb-2 flex h-5 items-center gap-1.5">
            <span className={cn('size-2 shrink-0 rounded-full ring-2', STAGE_DOT_CLASS[stage.status])}/>
            <span className={cn('text-xs font-medium', STAGE_TITLE_CLASS[stage.status])}>
                {stage.title}
            </span>
        </div>
    );
}

function StageContent({stage, hover}: { stage: Stage; hover: ReturnType<typeof useHoveredLabel> }) {
    if (stage.fields.length === 0) {
        return (
            <div
                className="flex min-h-12 items-center justify-center rounded-lg border border-dashed border-border/50 px-2 py-2 text-[11px] text-muted-foreground/60">
                {stage.emptyText}
            </div>
        );
    }

    return (
        <div
            className={cn(
                'rounded-lg border p-2',
                stage.status === 'failed'
                    ? 'border-destructive/30 bg-destructive/5'
                    : 'border-border/70 bg-muted/10',
            )}
        >
            <dl className="space-y-0.5">
                {stage.fields.map(({label, value}) => {
                    const isHovered = hover.isHovered(label);
                    const isDimmed = hover.isDimmed(label);
                    return (
                        <div
                            key={label}
                            onMouseEnter={() => hover.onHoverLabel(label)}
                            onMouseLeave={() => hover.onHoverLabel(null)}
                            className={cn(
                                'flex items-baseline justify-between gap-2 rounded-md px-1.5 py-1 transition-colors',
                                isDimmed && 'opacity-40',
                                isHovered && 'bg-primary/10 ring-1 ring-inset ring-primary/30',
                            )}
                        >
                            <dt className="shrink-0 text-[10px] leading-tight text-muted-foreground">{label}</dt>
                            <dd className="min-w-0 text-right wrap-break-word font-mono text-[11px] font-medium text-foreground">
                                {value}
                            </dd>
                        </div>
                    );
                })}
            </dl>
        </div>
    );
}

type TrapAttributes = UncommonTrapInfo['attributes'];

function getDisplayAttributes(attributes: TrapAttributes): [string, string][] {
    return Object.entries(attributes)
        .filter(([key]) => key !== 'bci')
        .sort(([a], [b]) => a.localeCompare(b));
}

function TrapsCount({count}: { count: number }) {
    return (
        <span
            className={cn('rounded-full px-2 py-0.5 text-[11px] font-medium tabular-nums', UNCOMMON_TRAP_COUNT_CLASS)}>
            {count}
        </span>
    );
}

function EmptyTrapsNotice() {
    return (
        <div
            className={cn(
                'mt-3 flex items-center gap-2 rounded-lg border border-dashed border-border/70 px-3 py-4 text-xs',
                UNCOMMON_TRAP_EMPTY_CLASS,
            )}>
            <span className="size-1.5 rounded-full bg-muted-foreground/40"/>
            No uncommon traps recorded.
        </div>
    );
}

function TrapIndexBadge({index}: { index: number }) {
    return (
        <span
            className={cn(
                'flex size-5 items-center justify-center rounded-md text-[11px] font-semibold',
                UNCOMMON_TRAP_INDEX_CLASS,
            )}>
            {index}
        </span>
    );
}

function TrapBciChip({bci}: { bci: UncommonTrapInfo['bci'] }) {
    return (
        <span
            className={cn(
                'rounded-md px-1.5 py-0.5 font-mono text-[11px] font-medium tabular-nums',
                UNCOMMON_TRAP_BCI_CLASS,
            )}
            title="Bytecode index"
        >
            bci {bci ?? '—'}
        </span>
    );
}

function TrapAttributeRow({label, value}: { label: string; value: string }) {
    return (
        <div className="flex items-baseline justify-between gap-3 py-1.5 not-last:border-b not-last:border-border/40">
            <dt className={cn('shrink-0 text-[11px]', UNCOMMON_TRAP_ATTR_NAME_CLASS)}>{label}</dt>
            <dd
                className={cn('min-w-0 truncate text-right text-[11px]', UNCOMMON_TRAP_ATTR_VALUE_CLASS)}
                title={value}
            >
                {value}
            </dd>
        </div>
    );
}

function TrapAttributeList({attributes}: { attributes: TrapAttributes }) {
    const entries = getDisplayAttributes(attributes);

    if (entries.length === 0) {
        return (
            <p className={cn('px-3 py-2.5 text-[11px]', UNCOMMON_TRAP_EMPTY_CLASS)}>
                No additional attributes.
            </p>
        );
    }

    return (
        <dl className="px-3 py-1.5">
            {entries.map(([label, value]) => (
                <TrapAttributeRow key={label} label={label} value={value}/>
            ))}
        </dl>
    );
}

function TrapCard({trap, position}: { trap: UncommonTrapInfo; position: number }) {
    return (
        <article
            className={cn(
                'group overflow-hidden rounded-lg border bg-card transition-colors',
                UNCOMMON_TRAP_CARD_CLASS,
                UNCOMMON_TRAP_CARD_HOVER_CLASS,
            )}>
            <header
                className={cn(
                    'flex items-center justify-between gap-3 border-b border-border/60 px-3 py-2',
                    UNCOMMON_TRAP_HEADER_CLASS,
                )}>
                <div className="flex items-center gap-2">
                    <TrapIndexBadge index={position}/>
                    <h4 className="text-xs font-medium text-foreground">Trap</h4>
                </div>
                <TrapBciChip bci={trap.bci}/>
            </header>
            <TrapAttributeList attributes={trap.attributes}/>
        </article>
    );
}

export function UncommonTraps({traps}: { traps: UncommonTrapInfo[] }) {
    return (
        <section className="mt-5 border-t border-border/70 pt-4">
            <div className="flex items-center gap-2">
                <h3 className="text-sm font-medium">Uncommon Traps</h3>
                <TrapsCount count={traps.length}/>
            </div>

            {traps.length === 0 ? (
                <EmptyTrapsNotice/>
            ) : (
                <div className="mt-3 grid grid-cols-1 gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
                    {traps.map((trap, index) => (
                        <TrapCard key={index} trap={trap} position={index + 1}/>
                    ))}
                </div>
            )}
        </section>
    );
}
