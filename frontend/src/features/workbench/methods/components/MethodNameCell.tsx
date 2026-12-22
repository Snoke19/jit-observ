import type {CompilationKind} from "@/lib/api/types/compilationKind.ts";
import type {Compiler} from "@/lib/api/types/compiler.ts";
import {kindBadge} from '@/lib/colors/compiler-colors.ts';
import {TableCell} from '@/components/ui/table.tsx';
import {MethodSignatureDisplay} from "@/components/common/MethodSignatureDisplay.tsx";
import {ClassificationBadge} from "@/components/common/ClassificationBadge.tsx";

type MethodNameCellProps = {
    returnTypeName: string | null;
    paramTypeNames: string[] | null;
    methodName: string;
    signature: string | null;
    kind: CompilationKind | null;
    compiler: Compiler | null;
};

export function MethodNameCell({
                                   returnTypeName,
                                   paramTypeNames,
                                   methodName,
                                   signature,
                                   kind,
                                   compiler
                               }: MethodNameCellProps) {
    const kindPill = kind !== null ? kindBadge(kind, compiler) : null;

    return (
        <TableCell className="min-w-80 px-3 py-2">
            <div className="min-w-74">
                <MethodSignatureDisplay returnTypeName={returnTypeName}
                                        paramTypeNames={paramTypeNames}
                                        methodName={methodName}
                                        signature={signature}
                                        trailing={kindPill !== null && (
                                            <ClassificationBadge
                                                badge={kindPill}
                                                className="shrink-0 font-mono text-[10px]"
                                                titlePrefix="Last compilation kind: "
                                            />
                                        )}/>
            </div>
        </TableCell>
    );
}
