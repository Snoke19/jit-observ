import {useMemo, useState} from 'react';
import {ArrowDown, ArrowUp, ChevronLeft, ChevronRight} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';
import {cn} from 'cn';
import type {MethodSummary} from '../method-summary.ts';
import {methodKey} from '../method-summary.ts';
import type {SortKey, SortState} from '../hooks/useMethodsQuery.ts';
import {formatBytes, formatCount, formatLogSeconds} from '@/lib/format.ts';
import {compactSignature, shortTypeName} from '../signatures.ts';
import {CompilerBadge, LevelBadge, MethodStatusBadge} from './indicators.tsx';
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
    selectedKey: string | null;
    onSelect: (summary: MethodSummary) => void;
};

type Column = {
    key: SortKey;
    label: string;
    headClassName?: string;
    numeric?: boolean;
};

const COLUMNS: Column[] = [
    {key: 'method', label: 'Method'},
    {key: 'compiler', label: 'Compiler'},
    {key: 'level', label: 'Level'},
    {key: 'attempts', label: 'Compilations', numeric: true},
    {key: 'nativeSize', label: 'Code size', numeric: true},
    {key: 'lastEmit', label: 'Last compiled', numeric: true},
    {key: 'status', label: 'Status'},
];

export function MethodsTable({summaries, sort, onSortToggle, selectedKey, onSelect}: MethodsTableProps) {
    const [page, setPage] = useState(0);
    const pageCount = Math.max(1, Math.ceil(summaries.length / PAGE_SIZE));
    const currentPage = Math.min(page, pageCount - 1);
    const visible = useMemo(
        () => summaries.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE),
        [summaries, currentPage],
    );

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
                        <MethodRow
                            key={methodKey(summary.method)}
                            summary={summary}
                            selected={methodKey(summary.method) === selectedKey}
                            onSelect={onSelect}
                        />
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
        <TableHead className={column.numeric ? 'text-right' : undefined}>
            <button
                type="button"
                onClick={() => onSortToggle(column.key)}
                className={cn(
                    'flex items-center gap-1 rounded-sm text-xs font-semibold uppercase tracking-wider',
                    column.numeric && 'flex-row-reverse',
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
    selected: boolean;
    onSelect: (summary: MethodSummary) => void;
};

function MethodRow({summary, selected, onSelect}: MethodRowProps) {
    const {method} = summary;

    return (
        <TableRow
            onClick={() => onSelect(summary)}
            data-state={selected ? 'selected' : undefined}
            className="cursor-pointer"
        >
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
                        <Badge variant="outline" className="font-mono text-[10px]"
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
            <TableCell><CompilerBadge compiler={summary.compiler}/></TableCell>
            <TableCell><LevelBadge level={summary.level}/></TableCell>
            <TableCell className="text-right">
                <span className="font-mono text-xs tabular-nums text-foreground">{summary.attempts}</span>
                {summary.attempts > 1 && (
                    <span className="ml-1 font-mono text-[10px] text-muted-foreground"
                          title="Emitted nmethods among the attempts">
                        ({summary.emissions} em.)
                    </span>
                )}
            </TableCell>
            <TableCell className="text-right font-mono text-xs tabular-nums text-foreground">
                {summary.nativeSize !== null ? (
                    <span
                        title={`Native size of the latest emission (compile id ${summary.latestEmission?.compileId})`}>
                        {formatBytes(summary.nativeSize)}
                    </span>
                ) : (
                    <span className="text-muted-foreground" title="No native size recorded for any emission">
                        Unknown
                    </span>
                )}
            </TableCell>
            <TableCell className="text-right font-mono text-xs tabular-nums text-foreground">
                {summary.lastEmitSeconds !== null ? (
                    <span title="Log time (JVM uptime) of the last successful emission">
                        {formatLogSeconds(summary.lastEmitSeconds)}
                    </span>
                ) : (
                    <span className="text-muted-foreground" title="No successful emission">—</span>
                )}
            </TableCell>
            <TableCell><MethodStatusBadge status={summary.status}/></TableCell>
        </TableRow>
    );
}
