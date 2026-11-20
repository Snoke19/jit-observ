import type {CompiledMethod} from '@/lib/api/types.ts';
import {COMPILER_LABELS, TIER_CLASS} from '@/lib/api/types/compiler.ts';
import {LEVEL_ABBREV} from '@/lib/api/types/level.ts';
import {Badge} from '@/components/ui/badge.tsx';
import {TableCell, TableRow} from '@/components/ui/table.tsx';
import {formatBytes, formatCount, formatSeconds} from '@/lib/format.ts';
import {CompilerDistribution} from './CompilerDistribution.tsx';
import {MethodNameCell} from './MethodNameCell.tsx';

type MethodRowProps = { method: CompiledMethod };

export function MethodRow({method}: MethodRowProps) {
    const {compileId, methodName, signature, lastCompiler, lastCompilationKind, lastLevel, iicount} = method;
    const name = signature ? `${signature}.${methodName}` : methodName;
    const dataId = compileId ? `${name}#${compileId}` : name;

    return (
        <TableRow data-id={dataId} className="border-b">
            <TableCell className="px-3 py-2.5">{compileId ?? 'N/A'}</TableCell>
            <MethodNameCell methodName={methodName} signature={signature} kind={lastCompilationKind}/>
            <TableCell className="px-3 py-2.5">
                {lastCompiler === null ? 'N/A' : (
                    <Badge variant="outline" className={`gap-1 ${TIER_CLASS[lastCompiler]}`}>
                        {COMPILER_LABELS[lastCompiler]}
                    </Badge>
                )}
            </TableCell>
            <TableCell className="px-3 py-2.5">
                {lastLevel === null ? 'N/A' : <Badge variant="outline">{LEVEL_ABBREV[lastLevel]}</Badge>}
            </TableCell>
            <TableCell className="num hot px-3 py-2.5 text-left font-mono text-xs tabular-nums text-foreground">
                {iicount === null ? 'N/A' : formatCount(iicount)}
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