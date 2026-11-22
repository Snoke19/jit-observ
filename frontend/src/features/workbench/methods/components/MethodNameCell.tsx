import {Fragment} from 'react';
import {TableCell} from "@/components/ui/table.tsx";
import {Badge} from "@/components/ui/badge.tsx";
import type {CompilationKind} from "@/lib/api/types/compilationKind.ts";
import type {Compiler} from "@/lib/api/types/compiler.ts";
import {kindBadge} from "@/lib/compiler-colors.ts";

type MethodNameCellProps = {
    returnTypeName: string;
    paramTypeNames: string[];
    methodName: string;
    signature: string | null;
    kind: CompilationKind | null;
    compiler: Compiler | null;
};

type ClassParts = { packageName: string; simpleName: string };

function splitClassName(signature: string): ClassParts | null {
    const lastDot = signature.lastIndexOf('.');
    return lastDot >= 0
        ? {packageName: signature.slice(0, lastDot + 1), simpleName: signature.slice(lastDot + 1)}
        : null;
}

export function MethodNameCell({
                                   returnTypeName,
                                   paramTypeNames,
                                   methodName,
                                   signature,
                                   kind,
                                   compiler
                               }: MethodNameCellProps) {
    const sigTitle = signature ? `${signature}.${methodName}` : methodName;
    const kindPill = kind !== null ? kindBadge(kind, compiler) : null;
    const classParts = signature ? splitClassName(signature) : null;

    return (
        <TableCell className="max-w-md px-3 py-2.5">
            <div className="flex min-w-0 items-baseline gap-2">
                <span className="min-w-0 wrap-anywhere whitespace-normal font-mono text-xs leading-snug">
                    <span className="text-sig-type">{returnTypeName}</span>
                    {' '}
                    <span className="font-semibold text-sig-name">{methodName}</span>
                    <span className="text-muted-foreground">{'('}</span>
                    {paramTypeNames.map((paramType, index) => (
                        <Fragment key={`${index}-${paramType}`}>
                            {index > 0 && <span className="text-muted-foreground">{', '}</span>}
                            <span className="text-sig-type">{paramType}</span>
                        </Fragment>
                    ))}
                    <span className="text-muted-foreground">{')'}</span>
                </span>
                {kindPill !== null && (
                    <Badge variant="ghost"
                           className={`shrink-0 font-mono text-[10px] ${kindPill.className}`}
                           title={`Last compilation kind: ${kindPill.title}`}>
                        {kindPill.label}
                    </Badge>
                )}
            </div>

            {signature && (
                <p className="mt-1 wrap-anywhere whitespace-normal font-mono text-xs leading-snug text-muted-foreground"
                   title={sigTitle}>
                    <span className="text-muted-foreground/70">└─ </span>
                    {classParts ? (
                        <>
                            <span className="text-muted-foreground/70">{classParts.packageName}</span>
                            <span className="font-medium text-sig-class">{classParts.simpleName}</span>
                        </>
                    ) : (
                        signature
                    )}
                </p>
            )}
        </TableCell>
    );
}
