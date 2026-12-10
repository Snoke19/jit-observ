import {kindBadge, visibleCompilerBadge} from "@/lib/compiler-colors.ts";
import {levelBadge} from "@/lib/level-colors.ts";
import {compilationKindOf, compilerOf, levelOf} from "@/lib/compilation.ts";
import {outcome} from "@/features/workbench/methods/details/model/compilationOutcome.ts";
import {cn} from "cn";
import {memo, type RefObject} from "react";
import {Badge} from "@/components/ui/badge.tsx";
import type {Attempt} from "@/features/workbench/methods/details/view/timeline/model/types.ts";
import {ROW_HEIGHT_PX, RULER_HEIGHT_PX} from "@/features/workbench/methods/details/view/timeline/model/constants.ts";

const COLUMNS = 'grid-cols-[40px_75px_52px_1fr]';

type AttemptRowsProps = {
    attempts: Attempt[];
    listRef: RefObject<HTMLDivElement | null>;
    selectedAttemptKey: string | null;
    onSelect: (key: string) => void;
};

export const AttemptRows = memo(
    function AttemptRows({attempts, listRef, selectedAttemptKey, onSelect}: AttemptRowsProps) {
        return (
            <div className="flex w-70 shrink-0 flex-col overflow-hidden border-r border-border">
                <AttemptRowsHeader/>
                <div className="min-h-0 flex-1 overflow-hidden">
                    <div ref={listRef} role="list">
                        {attempts.map(attempt => (
                            <AttemptRow
                                key={attempt.key}
                                attempt={attempt}
                                selected={attempt.key === selectedAttemptKey}
                                onSelect={onSelect}
                            />
                        ))}
                    </div>
                </div>
            </div>
        );
    }
);

type AttemptRowProps = {
    attempt: Attempt;
    selected: boolean;
    onSelect: (key: string) => void;
};

const AttemptRow = memo(
    function AttemptRow({attempt, selected, onSelect}: AttemptRowProps) {
        const entry = attempt.entry;
        const compiler = visibleCompilerBadge(entry);
        const compilerKind = compilationKindOf(entry);
        const levelValue = levelOf(entry);
        const level = levelValue ? levelBadge(levelValue) : null;
        const kind = compilerKind ? kindBadge(compilerKind, compilerOf(entry)) : null;
        const currentOutcome = outcome(entry);
        const select = () => onSelect(attempt.key);

        return (
            <div
                role="listitem"
                tabIndex={0}
                data-selected={selected ? 'true' : undefined}
                onClick={select}
                onKeyDown={event => {
                    if (event.key === 'Enter' || event.key === ' ') {
                        event.preventDefault();
                        select();
                    }
                }}
                className={cn(
                    'cursor-pointer border-b border-border/70 last:border-0 focus-visible:outline-none '
                    + 'focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring',
                    selected ? 'bg-accent text-accent-foreground' : 'hover:bg-muted/30',
                )}
                style={{height: ROW_HEIGHT_PX}}
            >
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
                        compilerKind === 'OSR' ? 'text-foreground' : 'text-muted-foreground')}>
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
);

function AttemptRowsHeader() {
    return (
        <div className="flex shrink-0 border-b border-border bg-muted px-3" style={{height: RULER_HEIGHT_PX}}>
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