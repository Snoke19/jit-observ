import {Fragment, type ReactNode} from 'react';
import {formatDeclaration, isConstructorName} from '@/lib/format.ts';
import {methodSignatureClass, splitClassName} from '@/lib/colors/method-signature-colors.ts';

export type MethodSignatureDisplayProps = {
    returnTypeName: string | null;
    paramTypeNames: readonly string[] | null;
    methodName: string;
    signature: string | null;
    /** Rendered beside the declaration line (e.g. the kind pill in the methods table). */
    trailing?: ReactNode;
};

/**
 * Two-line method identity shared by the compiled-methods table and the
 * timeline method combobox: the declaration (`returnType name(params)`) on
 * top, and the declaring class below as `└─ package.Class`, with the package
 * muted and the class a step stronger. Titles carry the plain-text forms.
 */
export function MethodSignatureDisplay({
                                           returnTypeName,
                                           paramTypeNames,
                                           methodName,
                                           signature,
                                           trailing,
                                       }: MethodSignatureDisplayProps) {
    const sigTitle = signature ? `${signature}.${methodName}` : methodName;
    const methodTitle = formatDeclaration({methodName, returnTypeName, paramTypeNames});
    const isConstructor = isConstructorName(methodName);
    const classParts = signature ? splitClassName(signature) : null;
    const parameterOccurrences = new Map<string, number>();

    return (
        <div className="min-w-0">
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
                {trailing}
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
    );
}
