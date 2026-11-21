import {TableCell} from "@/components/ui/table.tsx";
import {Badge} from "@/components/ui/badge.tsx";
import {shortTypeName} from '../signatures.ts';
import {
    COMPILATION_KIND_CLASS,
    COMPILATION_KIND_LABELS,
    type CompilationKind
} from "@/lib/api/types/compilationKind.ts";

type MethodNameCellProps = {
    methodName: string;
    signature: string | null;
    kind: CompilationKind | null;
};

export function MethodNameCell({methodName, signature, kind}: MethodNameCellProps) {
    const sigTitle = signature ? `${signature}.${methodName}` : methodName;
    const kindLabel = kind !== null ? COMPILATION_KIND_LABELS[kind] : '';
    const kindClass = kind !== null ? COMPILATION_KIND_CLASS[kind] : '';

    return (
        <TableCell className="max-w-md px-3 py-2.5">
            <div className="flex min-w-0 items-baseline gap-2">
                <span
                    className="min-w-0 wrap-break-word whitespace-normal font-mono text-xs font-semibold text-foreground">
                    {methodName}
                </span>
                {kind !== null && (
                    <Badge variant="outline"
                           className={`shrink-0 font-mono text-[10px] ${kindClass}`}
                           title={kindLabel ? `Last compilation kind: ${kindLabel}` : undefined}>
                        {kindLabel}
                    </Badge>
                )}
            </div>

            {signature && (
                <p className="mt-1 wrap-break-word whitespace-normal font-mono text-xs leading-snug text-muted-foreground"
                   title={sigTitle}>
                    <span className="cls">{shortTypeName(signature)}</span>.{methodName}
                </p>
            )}
        </TableCell>
    );
}