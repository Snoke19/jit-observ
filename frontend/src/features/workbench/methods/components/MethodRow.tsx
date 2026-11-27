import type {CompiledMethod} from '@/lib/api/types.ts';
import {classificationBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {Badge} from '@/components/ui/badge.tsx';
import {TableCell, TableRow} from '@/components/ui/table.tsx';
import {formatBytes, formatCount, formatSeconds} from '@/lib/format.ts';
import {useTableRowNavigation} from '@/hooks/useTableRowNavigation.ts';
import {CompilerDistribution} from './CompilerDistribution.tsx';
import {MethodNameCell} from './MethodNameCell.tsx';

type MethodRowProps = { method: CompiledMethod; destination: string };

type MeasurementCellProps = {
    value: number | null;
    format: (value: number | null) => string;
};

function MeasurementCell({value, format}: MeasurementCellProps) {
    return (
        <TableCell className="px-3 py-2.5">
            <div className="font-mono text-xs tabular-nums text-muted-foreground"
                 title={value !== null ? String(value) : undefined}>
                {format(value)}
            </div>
        </TableCell>
    );
}

export function MethodRow({method, destination}: MethodRowProps) {

    const handleRowClick = useTableRowNavigation(destination);
    const {compileId, methodName, signature, lastCompiler, lastCompilationKind, lastLevel, iicount} = method;
    const name = signature ? `${signature}.${methodName}` : methodName;
    const dataId = compileId ? `${name}#${compileId}` : name;
    const compilerBadge = lastCompiler === null ? null : classificationBadge(lastCompiler, null);
    const levelPill = levelBadge(lastLevel);

    return (
        <TableRow onClick={handleRowClick} className="cursor-pointer transition-colors" data-id={dataId}>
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
            <MeasurementCell value={method.nativeSize} format={formatBytes}/>
            <MeasurementCell value={method.queuedSeconds} format={formatSeconds}/>
            <MeasurementCell value={method.compileStartSeconds} format={formatSeconds}/>
            <MeasurementCell value={method.methodEmitSeconds} format={formatSeconds}/>
        </TableRow>
    );
}