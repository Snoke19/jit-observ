import {Fragment} from 'react';
import {TableCell} from '@/components/ui/table.tsx';
import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import type {Compiler} from '@/lib/api/types/compiler.ts';
import {kindBadge} from '@/lib/compiler-colors.ts';
import {formatDeclaration, isConstructorName} from '@/lib/format.ts';
import {methodSignatureClass, splitClassName} from '@/lib/method-signature-colors.ts';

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
    const sigTitle = signature ? `${signature}.${methodName}` : methodName;
    const methodTitle = formatDeclaration({methodName, returnTypeName, paramTypeNames});
    const isConstructor = isConstructorName(methodName);
    const kindPill = kind !== null ? kindBadge(kind, compiler) : null;
    const classParts = signature ? splitClassName(signature) : null;
    const parameterOccurrences = new Map<string, number>();

    return (
        <TableCell className="min-w-80 px-3 py-2">
            <div className="min-w-74">
                <div className="flex min-w-0 items-baseline gap-2">
                    <span className="min-w-0 wrap-anywhere whitespace-normal font-mono text-xs leading-snug"
                          title={methodTitle}>
                        {returnTypeName !== null && !isConstructor && (
                            <>
                                <span className={methodSignatureClass('type')}>{returnTypeName}</span>
                                {' '}
                            </>
                        )}
                        <span className={methodSignatureClass('method')}>{methodName}</span>
                        {paramTypeNames !== null && (
                            <>
                                <span className={methodSignatureClass('punctuation')}>{'('}</span>
                                {paramTypeNames.map((paramType, index) => {
                                    const occurrence = parameterOccurrences.get(paramType) ?? 0;
                                    parameterOccurrences.set(paramType, occurrence + 1);
                                    return (
                                        <Fragment key={JSON.stringify([paramType, occurrence])}>
                                            {index > 0 &&
                                                <span className={methodSignatureClass('punctuation')}>{', '}</span>}
                                            <span className={methodSignatureClass('type')}>{paramType}</span>
                                        </Fragment>
                                    );
                                })}
                                <span className={methodSignatureClass('punctuation')}>{')'}</span>
                            </>
                        )}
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
                    <p className="mt-1 wrap-anywhere whitespace-normal font-mono text-xs leading-snug"
                       title={sigTitle}>
                        <span className={methodSignatureClass('punctuation')}>└─ </span>
                        {classParts ? (
                            <>
                                <span className={methodSignatureClass('package')}>{classParts.packageName}</span>
                                <span className={methodSignatureClass('class')}>{classParts.simpleName}</span>
                            </>
                        ) : (
                            <span className={methodSignatureClass('package')}>{signature}</span>
                        )}
                    </p>
                )}
            </div>
        </TableCell>
    );
}
