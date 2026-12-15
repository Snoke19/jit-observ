import {
    Combobox,
    ComboboxContent,
    ComboboxEmpty,
    ComboboxInput,
    ComboboxItem,
    ComboboxList,
} from '@/components/ui/combobox.tsx';
import {MethodSignatureDisplay} from '@/components/common/MethodSignatureDisplay.tsx';
import {ApiError} from '@/lib/api/client.ts';
import {formatDeclaration} from '@/lib/format.ts';
import type {MethodOptionsState} from '../hooks/useMethodOptions.ts';
import {useMemo} from "react";

type MethodSelectorProps = {
    state: MethodOptionsState;
    value: string;
    onChange: (methodId: string) => void;
    onOpen: () => void;
};

export function MethodSelector({state, value, onChange, onOpen}: MethodSelectorProps) {
    const options = useMemo(
        () => state.kind === 'ready'
            ? state.options.map(option => ({
                ...option,
                value: option.methodId,
                label: formatDeclaration(option, {qualifyWithSignature: true}),
            }))
            : [],
        [state],
    );

    const selectedOption = useMemo(
        () => options.find(option => option.value === value) ?? null,
        [options, value],
    );

    if ((state.kind === 'error' && state.error instanceof ApiError && state.error.code === 'REPORT_READ_FAILED')
        || (state.kind === 'ready' && state.options.length === 0)) {
        return null;
    }

    const unavailable = state.kind === 'error';
    const placeholder = state.kind === 'loading'
        ? 'Loading methods...'
        : unavailable ? 'Methods unavailable' : 'Search methods…';

    return (
        <div className="flex items-end gap-2">
            <div className={"w-105 max-w-full"}>
                <Combobox items={options}
                          value={selectedOption ?? null}
                          onValueChange={option => onChange(option?.value ?? '')}
                          onOpenChange={open => {
                              if (open) onOpen();
                          }}
                          disabled={unavailable}
                >
                    <ComboboxInput aria-label="Method" placeholder={placeholder} showClear/>
                    <ComboboxContent>
                        {state.kind === 'loading' && (
                            <div role="status" className="w-full px-2 py-2.5 text-center text-sm text-muted-foreground">
                                Loading methods...
                            </div>
                        )}
                        {state.kind === 'ready' && <ComboboxEmpty>No methods found.</ComboboxEmpty>}
                        <ComboboxList>
                            {option => (
                                <ComboboxItem key={option.value}
                                              value={option}
                                              className="min-h-10 items-start whitespace-normal border-b border-border/60 py-2.5 pl-3 pr-10 last:border-b-0">
                                    <MethodSignatureDisplay returnTypeName={option.returnTypeName}
                                                            paramTypeNames={option.paramTypeNames}
                                                            methodName={option.methodName}
                                                            signature={option.signature}/>
                                </ComboboxItem>
                            )}
                        </ComboboxList>
                    </ComboboxContent>
                </Combobox>
            </div>
        </div>
    );
}