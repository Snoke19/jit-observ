import type {CompilationTimelineEntry} from "@/lib/api/types.ts";
import {classificationBadge, kindBadge} from "@/lib/compiler-colors.ts";
import {levelBadge} from "@/lib/level-colors.ts";
import {outcome} from "@/features/workbench/methods/details/compilationOutcome.ts";
import {cn} from "cn";
import {type RefObject} from "react";
import {Badge} from "@/components/ui/badge.tsx";
import type {Attempt} from "@/features/workbench/methods/details/view/timeline/types.ts";
import {ROW_HEIGHT, RULER_HEIGHT} from "@/features/workbench/methods/details/view/timeline/const.ts";

const COLUMNS = 'grid-cols-[40px_75px_52px_1fr]';

type AttemptListProps = {
    attempts: Attempt[];
    listRef: RefObject<HTMLDivElement | null>;
};

export function AttemptList({attempts, listRef}: AttemptListProps) {
    return (
        <div className="flex w-70 shrink-0 flex-col overflow-hidden border-r border-border">
            <AttemptListHeader/>
            <div className="min-h-0 flex-1 overflow-hidden">
                <div ref={listRef} role="list" aria-label="Compilation attempts">
                    {attempts.map(({key, entry}) => <AttemptRow key={key} entry={entry}/>)}
                </div>
            </div>
        </div>
    );
}

type AttemptRowProps = {
    entry: CompilationTimelineEntry;
};

function AttemptRow({entry}: AttemptRowProps) {
    const compiler = entry.compiler && !(entry.stale && entry.compiler === 'STALE_TASK')
        ? classificationBadge(entry.compiler, null)
        : null;
    const level = entry.level ? levelBadge(entry.level) : null;
    const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
    const currentOutcome = outcome(entry);

    return (
        <div role="listitem" className={cn('border-b border-border/70 last:border-0', ROW_HEIGHT)}>
            <div className={cn('grid h-full items-center gap-1 overflow-hidden px-3', COLUMNS)}>
                <span className="truncate font-mono text-xs font-semibold">
                    {entry.compileId === null ? '—' : `#${entry.compileId}`}
                </span>
                <div className="flex min-w-0 items-center gap-1.5 overflow-hidden">
                    {compiler && <Badge variant="ghost" className={compiler.className}>{compiler.label}</Badge>}
                    {level && <Badge variant="ghost" className={level.className}>{level.label}</Badge>}
                    {!compiler && !level && <span className="text-muted-foreground">-</span>}
                </div>
                <span className={cn('truncate text-xs',
                    entry.compilationKind === 'OSR' ? 'text-foreground' : 'text-muted-foreground')}>
                    {kind ? kind.label : '—'}
                </span>
                <div className="flex items-center justify-end gap-1">
                    <i className={cn('size-1.5 rounded-full', currentOutcome === 'Failed' ?
                        'bg-destructive' : currentOutcome === 'Installed' ? 'bg-success'
                            : currentOutcome === 'Stale' ? 'bg-compiler-stale' : 'bg-muted-foreground')}/>
                    <span className={cn('text-xs', currentOutcome === 'Failed' ?
                        'text-destructive' : currentOutcome === 'Installed' ? 'text-success'
                            : currentOutcome === 'Stale' ? 'text-compiler-stale' : 'text-muted-foreground')}>
                        {currentOutcome}
                    </span>
                </div>
            </div>
        </div>
    );
}

function AttemptListHeader() {
    return (
        <div className={cn('flex shrink-0 border-b border-border bg-muted px-3', RULER_HEIGHT)}>
            <div
                className={cn('grid w-full items-center gap-1 text-xs uppercase tracking-wider text-muted-foreground', COLUMNS)}>
                <span>ID</span>
                <span>Tier</span>
                <span>Kind</span>
                <span className="text-right">Outcome</span>
            </div>
        </div>
    );
}