import {Badge} from '@/components/ui/badge.tsx';
import {COMPILER_LABELS, formatLevel, methodKey, type MethodSummary, TIER_CLASS} from '../method-summary.ts';
import {TableCell, TableRow} from '@/components/ui/table.tsx';
import {formatBytes, formatCount, formatSeconds} from '@/lib/format.ts';
import {CompilerDistribution} from './CompilerDistribution.tsx';
import {MethodNameCell} from './MethodNameCell.tsx';

type MethodRowProps = {
    summary: MethodSummary;
};

export function MethodRow({summary}: MethodRowProps) {
    const {method} = summary;

    return (
        <TableRow data-id={methodKey(summary.method)} className="border-b">
            <TableCell className="px-3 py-2.5">
                {method.compileId}
            </TableCell>
            <MethodNameCell methodName={method.methodName} signature={method.signature}
                            kind={method.lastCompilationKind}/>
            <TableCell className="px-3 py-2.5">
                <Badge variant="outline" className={`gap-1 ${TIER_CLASS[summary.lastCompiler] ?? TIER_CLASS.UNKNOWN}`}>
                    {COMPILER_LABELS[summary.lastCompiler] ?? summary.lastCompiler}
                </Badge>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <Badge variant="outline">
                    {formatLevel(summary.lastLevel)}
                </Badge>
            </TableCell>
            <TableCell className="num hot px-3 py-2.5 text-left font-mono text-xs tabular-nums text-foreground">
                {summary.executions === null ? 'NA' : formatCount(summary.executions)}
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <CompilerDistribution compilerCounts={method.compilerCounts}/>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="size-col font-mono text-xs tabular-nums text-muted-foreground">
                    {formatBytes(method.nativeSize)}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="tstamp font-mono text-xs tabular-nums text-muted-foreground">
                    {formatSeconds(method.queuedSeconds)}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="tstamp font-mono text-xs tabular-nums text-muted-foreground">
                    {formatSeconds(method.compileStartSeconds)}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="tstamp font-mono text-xs tabular-nums text-muted-foreground">
                    {formatSeconds(method.methodEmitSeconds)}
                </div>
            </TableCell>
        </TableRow>
    );
}