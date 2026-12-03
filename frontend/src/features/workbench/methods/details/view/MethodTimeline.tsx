import {useState} from 'react';
import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {cn} from 'cn';
import {outcome} from "@/features/workbench/methods/details/compilationOutcome.ts";

type MethodTimelineProps = {
    entries: CompilationTimelineEntry[];
};

const COLUMNS = 'grid-cols-[40px_75px_52px_1fr]';
const ROW_HEIGHT = 'h-10';

function attemptKey(entry: CompilationTimelineEntry, index: number): string {
    return entry.compileId === null ? `attempt-${index}` : entry.compileId;
}

export default function MethodTimeline({entries}: MethodTimelineProps) {
    const [scrollTop, setScrollTop] = useState(0);

    return (
        <section className="rounded-[14px] border border-border bg-card p-5 text-card-foreground">
            <h2 className="font-semibold">Method compilation timeline</h2>

            <div className="mt-3 flex max-h-96 overflow-hidden rounded-[10px] border border-border">
                {entries.length === 0 ? <EmptyState/> : (
                    <>
                        <TimeLineTable entries={entries} scrollTop={scrollTop}/>
                        <TableCompilations setScrollTop={setScrollTop} entries={entries}/>
                    </>
                )}
            </div>
        </section>
    );
}

type TimeLineTableProps = {
    entries: CompilationTimelineEntry[];
    scrollTop: number;
};

function TimeLineTable({entries, scrollTop}: TimeLineTableProps) {
    return (
        <div className="flex w-70 shrink-0 flex-col overflow-hidden border-r border-border">
            <TimeLineColumns/>
            <div style={{transform: `translateY(${-scrollTop}px)`}}>
                {entries.map((entry, index) => {
                    return <TimeLineRow entry={entry} index={index}/>
                })}
            </div>
        </div>
    )
}

type TimeLineRowProps = {
    entry: CompilationTimelineEntry;
    index: number;
};

function TimeLineRow({entry, index}: TimeLineRowProps) {
    const key = attemptKey(entry, index);
    const compiler = entry.compiler ? classificationBadge(entry.compiler, null) : null;
    const level = entry.level ? levelBadge(entry.level) : null;
    const kind = entry.compilationKind ? kindBadge(entry.compilationKind, entry.compiler) : null;
    const currentOutcome = outcome(entry);

    return (
        <div key={key}
             data-attempt={key}
             className={cn('border-b border-border/70 last:border-0', ROW_HEIGHT)}>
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
                        'bg-destructive' : currentOutcome === 'Installed' ? 'bg-success' : 'bg-muted-foreground')}/>
                    <span className={cn('text-xs', currentOutcome === 'Failed' ?
                        'text-destructive' : currentOutcome === 'Installed' ? 'text-success' : 'text-muted-foreground')}>
                        {currentOutcome}
                    </span>
                </div>
            </div>
        </div>
    );
}

type TableCompilationsProps = {
    entries: CompilationTimelineEntry[];
    setScrollTop: (scrollTop: number) => void;
};

function TableCompilations({setScrollTop, entries}: TableCompilationsProps) {
    return (
        <div className="min-w-0 flex-1 overflow-auto"
             onScroll={event => setScrollTop(event.currentTarget.scrollTop)}>
            <div className="min-w-full">
                <div className="sticky top-0 z-10 h-8 border-b border-border bg-muted"/>
                {entries.map((entry, index) => (
                    <TableCompilationsEntry
                        key={attemptKey(entry, index)}
                        attemptKey={attemptKey(entry, index)}
                    />
                ))}
            </div>
        </div>
    )
}

type TableCompilationsEntryProps = {
    attemptKey: string;
};

function TableCompilationsEntry({attemptKey}: TableCompilationsEntryProps) {
    return (
        <div data-attempt={attemptKey} className={cn('border-b border-border/70 last:border-0', ROW_HEIGHT)}/>
    );
}

function EmptyState() {
    return (
        <div
            className="flex min-h-32 w-full items-center justify-center px-3 py-4 text-center text-xs text-muted-foreground">
            No compilation attempts were recorded.
        </div>
    )
}

function TimeLineColumns() {
    return (
        <div className="flex h-8 shrink-0 border-b border-border bg-muted px-3">
            <div
                className={cn('grid w-full items-center gap-1 text-xs uppercase tracking-wider text-muted-foreground', COLUMNS)}>
                <span>ID</span>
                <span>Tier</span>
                <span>Kind</span>
                <span className="text-right">Outcome</span>
            </div>
        </div>
    )
}