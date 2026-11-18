import {useState} from 'react';
import {ArrowDown, ArrowUp, ChevronLeft, ChevronRight} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';
import {cn} from 'cn';
import type {MethodSummary} from '../method-summary.ts';
import {COMPILER_LABELS, formatLevel, methodKey, TIER_CLASS} from '../method-summary.ts';
import type {SortKey, SortState} from '../hooks/useMethodsQuery.ts';
import {formatBytes, formatCount} from '@/lib/format.ts';
import {shortTypeName} from '../signatures.ts';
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
    {key: 'compiler', label: 'Tier'},
    {key: 'level', label: 'Level'},
    {key: 'iicount', label: 'iicount'},
    {key: 'comp', label: 'Compiles'},
    {key: 'native_size', label: 'Native Size'},
    {key: 'queued', label: 'Queued'},
    {key: 'compile_start', label: 'Compile Start'},
    {key: 'nmethod_emit', label: 'NMethod Emit'},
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
                    {visible.map((summary, index) => (
                        <MethodRow key={methodKey(summary.method, index)} summary={summary}/>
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
    const total = summary.compilations;
    const other = total - summary.c1Count - summary.c2Count;
    const c1Pct = total > 0 ? Math.round((summary.c1Count / total) * 100) : 0;
    const c2Pct = total > 0 ? Math.round((summary.c2Count / total) * 100) : 0;
    const otherPct = 100 - c1Pct - c2Pct;

    const levelLabel = formatLevel(summary.lastLevel);
    const sigTitle = method.signature
        ? `${method.signature}.${method.methodName}`
        : method.methodName;

    return (
        <TableRow data-id={methodKey(summary.method)} className="border-b">
            <TableCell className="max-w-md px-3 py-2.5">
                <div className="flex min-w-0 items-baseline gap-2">
                    <span className="truncate font-mono text-xs font-semibold text-foreground"
                          title={method.methodName}>
                        {method.methodName}
                    </span>
                    {summary.hasOsr && (
                        <Badge variant="outline"
                               className="shrink-0 font-mono text-[10px] text-warning border-warning/30 bg-warning/10"
                               title="At least one attempt was an on-stack replacement">
                            OSR
                        </Badge>
                    )}
                </div>
                {method.signature && (
                    <p className="truncate font-mono text-xs text-muted-foreground" title={sigTitle}>
                        <span className="cls">{shortTypeName(method.signature)}</span>.{method.methodName}
                    </p>
                )}
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <span
                    className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-xs font-medium border ${TIER_CLASS[summary.lastCompiler] ?? TIER_CLASS.UNKNOWN}`}>
                    <span className="dot w-1 h-1 rounded-full bg-current opacity-60"></span>
                    {COMPILER_LABELS[summary.lastCompiler] ?? summary.lastCompiler}
                </span>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <span
                    className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-xs font-medium border border-border bg-muted text-muted-foreground">
                    {levelLabel}
                </span>
            </TableCell>
            <TableCell className="num hot px-3 py-2.5 text-left font-mono text-xs tabular-nums text-foreground">
                {summary.executions !== null ? (
                    <span title="iicount of the most recent attempt that recorded one">
                        {formatCount(summary.executions)}
                    </span>
                ) : (
                    <span className="text-muted-foreground" title="No invocation count recorded">-</span>
                )}
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="flex items-center gap-2"
                     title={`C1: ${summary.c1Count} · C2: ${summary.c2Count} · other: ${other}`}>
                    <span className="total font-mono text-xs text-muted-foreground">{total}</span>
                    <span className="bar flex-1 h-1.5 rounded-full overflow-hidden bg-muted/50">
                        {c1Pct > 0 && <span className="s-c2 block h-full bg-info" style={{width: `${c1Pct}%`}}/>}
                        {c2Pct > 0 && <span className="s-c1 block h-full bg-success" style={{width: `${c2Pct}%`}}/>}
                        {otherPct > 0 && <span className="block h-full bg-muted" style={{width: `${otherPct}%`}}/>}
                    </span>
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="size-col font-mono text-xs tabular-nums text-muted-foreground">
                    {method.nativeSize !== null ? formatBytes(method.nativeSize) : '-'}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="tstamp font-mono text-xs tabular-nums text-muted-foreground">
                    {method.compileStartSeconds !== null
                        ? `${Math.round(method.compileStartSeconds * 1000) / 1000}s`
                        : <span className="text-muted-foreground">-</span>}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="tstamp font-mono text-xs tabular-nums text-muted-foreground">
                    {method.methodEmitSeconds !== null
                        ? `${Math.round(method.methodEmitSeconds * 1000) / 1000}s`
                        : <span className="text-muted-foreground">-</span>}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="tstamp font-mono text-xs tabular-nums text-muted-foreground">
                    {method.compileStartSeconds !== null && method.methodEmitSeconds !== null
                        ? `${Math.round((method.methodEmitSeconds - method.compileStartSeconds) * 1000) / 1000}s`
                        : <span className="text-muted-foreground">-</span>}
                </div>
            </TableCell>
        </TableRow>
    );
}
