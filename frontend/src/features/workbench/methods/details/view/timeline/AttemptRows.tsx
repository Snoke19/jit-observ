import {memo, type RefObject} from 'react';
import {cn} from 'cn';
import {Badge} from '@/components/ui/badge';
import {kindBadge, visibleCompilerBadge} from '@/lib/compiler-colors';
import {levelBadge} from '@/lib/level-colors';
import {compilationKindOf, compilerOf, levelOf} from '@/lib/compilation';
import type {CompilationTimelineEntry} from '@/lib/api/types';
import type {Attempt} from '@/features/workbench/methods/details/view/timeline/model/types';
import {ROW_HEIGHT_PX, RULER_HEIGHT_PX,} from '@/features/workbench/methods/details/view/timeline/model/constants';

const FIXED_COLUMN_WIDTH_PX = 45;
const FIXED_COLUMN_COUNT = 4;

const HEADER_COLUMNS = ['ID', 'Tier', 'Lvl', 'Kind', 'Outcome'] as const;

type BadgeSpec = {
    label: string;
    className: string;
    title?: string;
};

type Outcome = 'Installed' | 'Failed' | 'Unknown';

const OUTCOME_STYLES: Record<Outcome, { dot: string; text: string }> = {
    Installed: {dot: 'bg-success', text: 'text-success'},
    Failed: {dot: 'bg-destructive', text: 'text-destructive'},
    Unknown: {dot: 'bg-muted-foreground', text: 'text-muted-foreground'},
};

function outcomeOf(entry: CompilationTimelineEntry): Outcome {
    if (entry.taskFailed) return 'Failed';
    if (entry.installed) return 'Installed';
    return 'Unknown';
}

function badgesOf(entry: CompilationTimelineEntry) {
    const level = levelOf(entry);
    const kind = compilationKindOf(entry);

    return {
        compiler: visibleCompilerBadge(entry) as BadgeSpec | null,
        level: level ? (levelBadge(level) as BadgeSpec | null) : null,
        kind: kind ? (kindBadge(kind, compilerOf(entry)) as BadgeSpec | null) : null,
        outcome: outcomeOf(entry),
    };
}

function ColumnGroup() {
    return (
        <colgroup>
            {Array.from({length: FIXED_COLUMN_COUNT}, (_, index) => (
                <col key={index} style={{width: FIXED_COLUMN_WIDTH_PX}}/>
            ))}
            <col/>
        </colgroup>
    );
}

function AttemptRowsHeader() {
    return (
        <div className="shrink-0 border-b border-border bg-muted/60 backdrop-blur-sm" style={{height: RULER_HEIGHT_PX}}>
            <table className="w-full table-fixed border-collapse">
                <ColumnGroup/>
                <thead>
                <tr style={{height: RULER_HEIGHT_PX}}>
                    {HEADER_COLUMNS.map(label => (
                        <th key={label} scope="col"
                            className="p-1 text-left text-[10px] font-semibold uppercase text-muted-foreground/80">
                            {label}
                        </th>
                    ))}
                </tr>
                </thead>
            </table>
        </div>
    );
}

function BadgeCell({badge}: { badge: BadgeSpec | null }) {
    if (!badge) {
        return <span className="text-xs text-muted-foreground">N/A</span>;
    }
    return (
        <Badge variant="ghost" className={cn('w-fit max-w-full truncate', badge.className)} title={badge.title}>
            {badge.label}
        </Badge>
    );
}

function OutcomeCell({outcome}: { outcome: Outcome }) {
    const {dot, text} = OUTCOME_STYLES[outcome];

    return (
        <div className="flex items-center justify-start gap-1.5">
            <span aria-hidden className={cn('size-1.5 shrink-0 rounded-full', dot)}/>
            <span className={cn('whitespace-nowrap text-xs font-medium', text)}>{outcome}</span>
        </div>
    );
}

type AttemptRowProps = {
    attempt: Attempt;
    selected: boolean;
    onSelect: (key: string) => void;
};

const AttemptRow = memo(function AttemptRow({attempt, selected, onSelect}: AttemptRowProps) {
    const {entry} = attempt;
    const {compiler, level, kind, outcome} = badgesOf(entry);

    return (
        <tr
            tabIndex={0}
            data-selected={selected ? 'true' : undefined}
            onClick={() => onSelect(attempt.key)}
            className={cn(
                'cursor-pointer border-b border-border/70 transition-colors last:border-0',
                'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring',
                selected ? 'bg-accent text-accent-foreground' : 'hover:bg-muted/30',
            )}
            style={{height: ROW_HEIGHT_PX}}
        >
            <td className="pl-1 text-left align-middle">
                <span className="truncate font-mono text-xs font-semibold tabular-nums">
                    {entry.compileId === null ? 'N/A' : `#${entry.compileId}`}
                </span>
            </td>
            <td className="px-1 text-left text-xs">
                <BadgeCell badge={compiler}/>
            </td>
            <td className="px-1 text-left text-xs">
                <BadgeCell badge={level}/>
            </td>
            <td className="pl-1 text-left text-xs">
                {kind?.label ?? 'N/A'}
            </td>
            <td className="pl-1 text-right align-middle">
                <OutcomeCell outcome={outcome}/>
            </td>
        </tr>
    );
});

type AttemptRowsProps = {
    attempts: readonly Attempt[];
    listRef: RefObject<HTMLDivElement | null>;
    selectedAttemptKey: string | null;
    onSelect: (key: string) => void;
};

export const AttemptRows = memo(function AttemptRows({
                                                         attempts,
                                                         listRef,
                                                         selectedAttemptKey,
                                                         onSelect,
                                                     }: AttemptRowsProps) {
    return (
        <div className="flex w-56 shrink-0 flex-col overflow-hidden border-r border-border sm:w-64 lg:w-72">
            <AttemptRowsHeader/>
            <div className="min-h-0 flex-1 overflow-hidden">
                <div ref={listRef}>
                    <table className="w-full table-fixed border-collapse">
                        <ColumnGroup/>
                        <tbody>
                        {attempts.map(attempt => (
                            <AttemptRow
                                key={attempt.key}
                                attempt={attempt}
                                selected={attempt.key === selectedAttemptKey}
                                onSelect={onSelect}
                            />
                        ))}
                        </tbody>
                    </table>
                </div>
            </div>
        </div>
    );
});