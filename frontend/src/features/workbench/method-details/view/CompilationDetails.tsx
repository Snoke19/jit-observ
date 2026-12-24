import {Fragment, useState} from 'react';
import {ArrowDown} from 'lucide-react';
import type {CompilationTagInfo, CompilationTimelineEntry, UncommonTrapInfo} from '@/lib/api/types.ts';
import {getCompilationKind, getCompilationLevel, getCompiler,} from '@/lib/compilation-metadata.ts';
import {type BadgeData, ClassificationBadge} from '@/components/common/ClassificationBadge.tsx';
import {classificationBadge} from '@/lib/colors/compiler-colors.ts';
import {levelBadge} from '@/lib/colors/level-colors.ts';
import {
    type LifecycleStageKey,
    type LifecycleStageStatus,
    lifecycleStageStyle,
} from '@/lib/colors/compilation-lifecycle-colors.ts';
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
import {TagNode} from "@/features/workbench/method-details/view/TagTree.tsx";

type CompilationDetailsProps = {
    compilation: CompilationTimelineEntry;
};

type Stage = {
    key: LifecycleStageKey;
    title: string;
    status: LifecycleStageStatus;
    emptyText: string;
    attributes: Record<string, string>;
    additionalTags: CompilationTagInfo[];
};

type Outcome = 'installed' | 'failed' | 'unknown';

type StageRecord = {
    attributes?: Record<string, string>;
    additionalTags?: CompilationTagInfo[] | null;
};

const STAGE_TAG_NAME: Record<LifecycleStageKey, string> = {
    queued: 'task_queued',
    task: 'task',
    nmethod: 'nmethod',
    taskDone: 'task_done',
};

const STAGES: Array<{
    key: LifecycleStageKey;
    title: string;
    pick: (c: CompilationTimelineEntry) => StageRecord | null
}> = [
    {key: 'queued', title: 'Queued', pick: c => c.queued},
    {key: 'task', title: 'Task', pick: c => c.task},
    {key: 'nmethod', title: 'Nmethod', pick: c => c.nmethod},
    {key: 'taskDone', title: 'Task Done', pick: c => c.taskDone},
];

const OUTCOME_BADGE: Record<Outcome, { label: string; className: string }> = {
    installed: {label: 'Installed', className: 'bg-success/10 text-success'},
    failed: {label: 'Failed', className: 'bg-destructive/10 text-destructive'},
    unknown: {label: 'Unknown', className: 'bg-muted text-muted-foreground'},
};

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
        const event = pick(compilation);
        const failed = key === 'taskDone' && event !== null && compilation.taskFailed;
        const status: LifecycleStageStatus = event === null ? 'absent' : failed ? 'failed' : 'present';
        const emptyText = key === 'nmethod' && compilation.taskFailed ? 'Not installed' : 'Not recorded';
        return {
            key,
            title,
            status,
            emptyText,
            attributes: event?.attributes ?? {},
            additionalTags: event?.additionalTags ?? [],
        };
    });

    const outcome: Outcome = compilation.taskFailed ? 'failed' : compilation.installed ? 'installed' : 'unknown';
    const hasAnyEvents = stages.some(s => s.status !== 'absent');

    const compiler = getCompiler(compilation);
    const kind = getCompilationKind(compilation);
    const level = getCompilationLevel(compilation);
    const compilerClassification = compiler !== null || kind !== null
        ? classificationBadge(compiler, kind)
        : null;
    const levelClassification = level !== null ? levelBadge(level) : null;

    return (
        <section className="mt-4 rounded-xl border border-border bg-background/50 p-4">
            <CompilationDetailsHeader
                compileId={compilation.compileId}
                outcome={outcome}
                compilerClassification={compilerClassification}
                levelClassification={levelClassification}
            />

            {compilation.failureReason && (
                <FailureReasonNotice reason={compilation.failureReason}/>
            )}

            {hasAnyEvents && (
                <StagePipeline stages={stages} hover={hover}/>
            )}

            <UncommonTraps traps={compilation.task?.uncommonTraps ?? []}/>
        </section>
    );
}

type CompilationDetailsHeaderProps = {
    compileId: string | null;
    outcome: Outcome;
    compilerClassification: BadgeData | null;
    levelClassification: BadgeData | null;
};

function CompilationDetailsHeader({
                                      compileId,
                                      outcome,
                                      compilerClassification,
                                      levelClassification,
                                  }: CompilationDetailsHeaderProps) {
    const badge = OUTCOME_BADGE[outcome];
    return (
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border/70 pb-3">
            <div className="flex min-w-0 flex-wrap items-center gap-2">
                <h2 className="text-base font-semibold">Compilation details</h2>
                {compileId !== null && (
                    <span
                        className="rounded-md bg-muted px-1.5 py-0.5 font-mono text-xs tabular-nums text-muted-foreground">
                        #{compileId}
                    </span>
                )}
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
                {compilerClassification !== null && <ClassificationBadge badge={compilerClassification}/>}
                {levelClassification !== null && <ClassificationBadge badge={levelClassification}/>}
                <span className={cn('rounded-full px-2 py-0.5 text-xs font-medium', badge.className)}>
                    {badge.label}
                </span>
            </div>
        </div>
    );
}

function FailureReasonNotice({reason}: { reason: string }) {
    return (
        <div
            className="mt-3 flex items-start gap-2 rounded-md border border-destructive/20 bg-destructive/5 px-3 py-2.5">
            <span aria-hidden className="mt-0.5 text-sm leading-5 text-destructive">⚠</span>
            <div className="min-w-0">
                <h3 className="text-sm font-semibold leading-5 text-destructive">Failure reason</h3>
                <p className="mt-0.5 wrap-break-word text-sm leading-snug text-destructive/90">{reason}</p>
            </div>
        </div>
    );
}

type StagePipelineProps = {
    stages: Stage[];
    hover: ReturnType<typeof useHoveredLabel>;
};


function StagePipeline({stages, hover}: StagePipelineProps) {
    return (
        <ol className="mt-4 flex flex-col gap-1.5">
            {stages.map((stage, index) => (
                <Fragment key={stage.key}>
                    <StageRow stage={stage} hover={hover}/>
                    {index < stages.length - 1 && (
                        <StageConnector
                            active={stage.status !== 'absent' && stages[index + 1].status !== 'absent'}
                        />
                    )}
                </Fragment>
            ))}
        </ol>
    );
}

function StageConnector({active}: { active: boolean }) {
    const color = active ? 'text-muted-foreground/60' : 'text-muted-foreground/25';
    return (
        <li aria-hidden className="flex h-4 items-center">
            <div className="flex w-32 shrink-0 items-center justify-center">
                <ArrowDown className={cn('size-3.5', color)}/>
            </div>
        </li>
    );
}

function StageRow({stage, hover}: { stage: Stage; hover: ReturnType<typeof useHoveredLabel> }) {
    return (
        <li className="flex items-stretch gap-3">
            <StageHeader stage={stage}/>
            <StageContent stage={stage} hover={hover}/>
        </li>
    );
}

function StageHeader({stage}: { stage: Stage }) {
    const style = lifecycleStageStyle(stage.key, stage.status);
    return (
        <div className="flex w-32 shrink-0 items-center gap-1.5 pt-1.5">
            <span className={cn('size-2 shrink-0 rounded-full', style.dot)}/>
            <span className={cn('truncate text-sm font-semibold', style.title)}>
                {stage.title}
            </span>
        </div>
    );
}

function StageContent({stage, hover}: { stage: Stage; hover: ReturnType<typeof useHoveredLabel> }) {
    const style = lifecycleStageStyle(stage.key, stage.status);

    if (stage.status === 'absent') {
        return (
            <div
                className="flex min-h-10 flex-1 items-center rounded-lg border border-dashed border-border/50 px-3 py-2 text-xs text-muted-foreground/60">
                {stage.emptyText}
            </div>
        );
    }

    const rootTag: CompilationTagInfo = {
        tagName: STAGE_TAG_NAME[stage.key],
        attributes: stage.attributes,
        children: stage.additionalTags,
    };

    return (
        <div
            className={cn('min-w-0 flex-1 rounded-lg border border-border/70 border-t-2 bg-muted/10 p-1.5', style.cardAccent,)}>
            <TagNode tag={rootTag} depth={0} hover={hover}/>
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
            className={cn('rounded-full px-2 py-0.5 text-xs font-medium tabular-nums', UNCOMMON_TRAP_COUNT_CLASS)}>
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
                'flex size-5 items-center justify-center rounded-md text-xs font-semibold',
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
                'rounded-md px-1.5 py-0.5 font-mono text-xs font-medium tabular-nums',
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
            <dt className={cn('shrink-0 text-xs', UNCOMMON_TRAP_ATTR_NAME_CLASS)}>{label}</dt>
            <dd
                className={cn('min-w-0 truncate text-right text-xs', UNCOMMON_TRAP_ATTR_VALUE_CLASS)}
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
            <p className={cn('px-3 py-2.5 text-xs', UNCOMMON_TRAP_EMPTY_CLASS)}>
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
                <div className="mt-3 grid grid-cols-1 gap-2.5 sm:grid-cols-3 lg:grid-cols-6">
                    {traps.map((trap, index) => (
                        <TrapCard key={index} trap={trap} position={index + 1}/>
                    ))}
                </div>
            )}
        </section>
    );
}
