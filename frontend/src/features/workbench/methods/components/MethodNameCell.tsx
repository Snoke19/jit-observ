import {TableCell} from "@/components/ui/table.tsx";
import {Badge} from "@/components/ui/badge.tsx";
import {shortTypeName} from '../signatures.ts';

type MethodNameCellProps = {
    methodName: string;
    signature: string | null;
    hasOsr: boolean;
};

export function MethodNameCell({methodName, signature, hasOsr}: MethodNameCellProps) {
    const sigTitle = signature ? `${signature}.${methodName}` : methodName;

    return (
        <TableCell className="max-w-md px-3 py-2.5">
            <div className="flex min-w-0 items-baseline gap-2">
                <span className="truncate font-mono text-xs font-semibold text-foreground" title={methodName}>
                    {methodName}
                </span>
                {hasOsr && (
                    <Badge variant="outline"
                           className="shrink-0 font-mono text-[10px] text-warning border-warning/30 bg-warning/10"
                           title="At least one attempt was an on-stack replacement">
                        OSR
                    </Badge>
                )}
            </div>

            {signature && (
                <p className="truncate font-mono text-xs text-muted-foreground" title={sigTitle}>
                    <span className="cls">{shortTypeName(signature)}</span>.{methodName}
                </p>
            )}
        </TableCell>
    );
}