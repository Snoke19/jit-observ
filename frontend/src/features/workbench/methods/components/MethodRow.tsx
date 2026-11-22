import type {CompiledMethod} from '@/lib/api/types.ts';
import {classificationBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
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
    const compilerBadge = lastCompiler === null ? null : classificationBadge(lastCompiler, null);
    const levelPill = levelBadge(lastLevel);

    return (
        <TableRow data-id={dataId}>
            <TableCell className="px-3 py-2.5">{compileId ?? 'N/A'}</TableCell>
            <MethodNameCell returnTypeName={method.returnTypeName}
                            paramTypeNames={method.paramTypeNames}
                            methodName={methodName}
                            signature={signature}
                            kind={lastCompilationKind}
                            compiler={lastCompiler}/>
            <TableCell className="px-3 py-2.5">
                {compilerBadge === null ? 'N/A' : (
                    <Badge variant="ghost" title={compilerBadge.title} className={compilerBadge.className}>
                        {compilerBadge.label}
                    </Badge>
                )}
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <Badge variant="ghost" title={levelPill.title} className={levelPill.className}>
                    {levelPill.label}
                </Badge>
            </TableCell>
            <TableCell className="px-3 py-2.5 font-mono text-xs tabular-nums text-muted-foreground">
                {iicount === null ? 'N/A' : formatCount(iicount)}
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <CompilerDistribution compilerCounts={method.compilerCounts}/>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="font-mono text-xs tabular-nums text-muted-foreground"
                     title={method.nativeSize !== null ? String(method.nativeSize) : undefined}>
                    {formatBytes(method.nativeSize)}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="font-mono text-xs tabular-nums text-muted-foreground"
                     title={method.queuedSeconds !== null ? String(method.queuedSeconds) : undefined}>
                    {formatSeconds(method.queuedSeconds)}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="font-mono text-xs tabular-nums text-muted-foreground"
                     title={method.compileStartSeconds !== null ? String(method.compileStartSeconds) : undefined}>
                    {formatSeconds(method.compileStartSeconds)}
                </div>
            </TableCell>
            <TableCell className="px-3 py-2.5">
                <div className="font-mono text-xs tabular-nums text-muted-foreground"
                     title={method.methodEmitSeconds !== null ? String(method.methodEmitSeconds) : undefined}>
                    {formatSeconds(method.methodEmitSeconds)}
                </div>
            </TableCell>
        </TableRow>
    );
}