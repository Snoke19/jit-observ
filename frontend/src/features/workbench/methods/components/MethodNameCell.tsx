import {TableCell} from "@/components/ui/table.tsx";
import {Badge} from "@/components/ui/badge.tsx";
import {shortTypeName} from '../signatures.ts';
import {COMPILATION_KIND_CLASS, COMPILATION_KIND_LABELS} from '../method-summary.ts';
import type {CompilationKind} from '@/lib/api/types.ts';

type MethodNameCellProps = {
    methodName: string;
    signature: string | null;
    kind: CompilationKind;
};

export function MethodNameCell({methodName, signature, kind}: MethodNameCellProps) {
    const sigTitle = signature ? `${signature}.${methodName}` : methodName;
    const kindLabel = COMPILATION_KIND_LABELS[kind];

    return (
        <TableCell className="max-w-md px-3 py-2.5">
            <div className="flex min-w-0 items-baseline gap-2">
                <span className="truncate font-mono text-xs font-semibold text-foreground" title={methodName}>
                    {methodName}
                </span>
                <Badge variant="outline"
                       className={`shrink-0 font-mono text-[10px] ${COMPILATION_KIND_CLASS[kind]}`}
                       title={`Last compilation kind: ${kindLabel}`}>
                    {kindLabel}
                </Badge>
            </div>

            {signature && (
                <p className="mt-1 truncate font-mono text-xs leading-snug text-muted-foreground" title={sigTitle}>
                    <span className="cls">{shortTypeName(signature)}</span>.{methodName}
                </p>
            )}
        </TableCell>
    );
}