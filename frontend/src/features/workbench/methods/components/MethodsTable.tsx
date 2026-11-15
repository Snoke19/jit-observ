import {useState} from 'react';
import {ArrowDown, ArrowUp, ChevronLeft, ChevronRight} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';
import {cn} from 'cn';
import type {MethodSummary} from '../method-summary.ts';
import {methodKey} from '../method-summary.ts';
import type {SortKey, SortState} from '../hooks/useMethodsQuery.ts';
import {formatCount} from '@/lib/format.ts';
import {compactSignature, shortTypeName} from '../signatures.ts';
import {CompilerBadge} from './MethodBadges.tsx';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName,
} from '@/components/common/table/table-styles.ts';
import {Button} from '@/components/ui/button.tsx';

const PAGE_SIZE = 100;

type MethodsTableProps = {
    summaries: MethodSummary[];
    sort: SortState;
    onSortToggle: (key: SortKey) => void;
};

type Column = {
    key: SortKey;
    label: string;
};

const COLUMNS: Column[] = [
    {key: 'method', label: 'Method'},
    {key: 'execution', label: 'Executions'},
    {key: 'compilation', label: 'Compilation'},
    {key: 'comp', label: 'Compilations'},
    {key: 'c1', label: 'C1'},
    {key: 'c2', label: 'C2'},
    {key: 'deopt', label: 'Deopts'},
];

export function MethodsTable({summaries, sort, onSortToggle}: MethodsTableProps) {
    const [page, setPage] = useState(0);
    const [lastSummaries, setLastSummaries] = useState(summaries);
    if (lastSummaries !== summaries) {
        setLastSummaries(summaries);
        setPage(0);
    }

    const pageCount = Math.max(1, Math.ceil(summaries.length / PAGE_SIZE));
    const currentPage = Math.min(page, pageCount - 1);
    const visible = summaries.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE);

    return (
        <div>
            <Table className={`${dataTableClassName} min-w-4xl`}>
                <TableHeader className={dataTableHeaderClassName}>
                    <TableRow className="hover:bg-transparent">
                        {COLUMNS.map((column) => (
                            <SortableHead
                                key={column.key}
                                column={column}
                                sort={sort}
                                onSortToggle={onSortToggle}
                            />
                        ))}
                    </TableRow>
                </TableHeader>
                <TableBody className={dataTableBodyClassName}>
                    {visible.map((summary) => (
                        <MethodRow key={methodKey(summary.method)} summary={summary}/>
                    ))}
                </TableBody>
            </Table>

            {pageCount > 1 && (
                <div
                    className="flex items-center justify-between gap-3 bg-muted/50 px-3 py-2 text-xs text-muted-foreground">
                    <p>
                        Showing {currentPage * PAGE_SIZE + 1}–{Math.min((currentPage + 1) * PAGE_SIZE, summaries.length)} of{' '}
                        {formatCount(summaries.length)}
                    </p>
                    <div className="flex items-center gap-1">
                        <Button variant="ghost" size="icon" className="size-7" disabled={currentPage === 0}
                                onClick={() => setPage(currentPage - 1)}>
                            <ChevronLeft/>
                        </Button>
                        <span className="font-mono tabular-nums">
                            {currentPage + 1} / {pageCount}
                        </span>
                        <Button variant="ghost" size="icon" className="size-7" disabled={currentPage >= pageCount - 1}
                                onClick={() => setPage(currentPage + 1)}>
                            <ChevronRight/>
                        </Button>
                    </div>
                </div>
            )}
        </div>
    );
}

type SortableHeadProps = {
    column: Column;
    sort: SortState;
    onSortToggle: (key: SortKey) => void;
};

function SortableHead({column, sort, onSortToggle}: SortableHeadProps) {
    const active = sort.key === column.key;
    const direction = active ? sort.direction : null;

    return (
        <TableHead>
            <button
                type="button"
                onClick={() => onSortToggle(column.key)}
                className={cn(
                    'flex items-center gap-1 rounded-sm text-xs font-semibold uppercase tracking-wider',

                    active ? 'text-foreground' : 'text-muted-foreground hover:text-foreground',
                )}
            >
                {column.label}
                {direction === 'asc' && <ArrowUp className="size-3"/>}
                {direction === 'desc' && <ArrowDown className="size-3"/>}
            </button>
        </TableHead>
    );
}

type MethodRowProps = {
    summary: MethodSummary;
};

function MethodRow({summary}: MethodRowProps) {
    const {method} = summary;

    return (
        <TableRow>
            <TableCell className="max-w-md">
                <div className="flex min-w-0 items-baseline gap-2">
                    <span className="truncate font-mono text-xs font-semibold text-foreground"
                          title={method.memberName}>
                        {method.memberName}
                    </span>
                    {method.constructor && (
                        <span className="shrink-0 font-mono text-[10px] text-muted-foreground uppercase">
                            ctor
                        </span>
                    )}
                    {summary.hasOsr && (
                        <Badge variant="outline"
                               className="border-warning/30 bg-warning/10 font-mono text-[10px] text-warning"
                               title="At least one attempt was an on-stack replacement">
                            OSR
                        </Badge>
                    )}
                </div>
                <p className="truncate font-mono text-xs text-muted-foreground"
                   title={method.classSignature ?? undefined}>
                    {method.classSignature ? shortTypeName(method.classSignature) : 'class unknown'}
                    <span className="text-muted-foreground/60">
                        {`.${compactSignature(method)}`}
                    </span>
                </p>
            </TableCell>
            <TableCell className="text-left font-mono text-xs tabular-nums text-foreground">
                {summary.executions !== null ? (
                    <span title="iicount of the most recent attempt that recorded one">
                        {formatCount(summary.executions)}
                    </span>
                ) : (
                    <span className="text-muted-foreground" title="No invocation count recorded">-</span>
                )}
            </TableCell>
            <TableCell><CompilerBadge compiler={summary.lastCompiler}/></TableCell>
            <TableCell className="text-left font-mono text-xs tabular-nums text-foreground">
                {formatCount(summary.compilations)}
            </TableCell>
            <TableCell className="text-left font-mono text-xs tabular-nums text-info">
                {formatCount(summary.c1Count)}
            </TableCell>
            <TableCell className="text-left font-mono text-xs tabular-nums text-success">
                {formatCount(summary.c2Count)}
            </TableCell>
            <TableCell className="text-left font-mono text-xs tabular-nums text-destructive">
                {formatCount(summary.deoptCount)}
            </TableCell>
        </TableRow>
    );
}
