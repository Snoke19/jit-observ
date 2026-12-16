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
import type {MethodOption} from '@/lib/api/types.ts';
import type {MethodOptionsState} from '../hooks/useMethodOptions.ts';
import {useMemo} from 'react';

const REPORT_READ_FAILED_CODE = 'REPORT_READ_FAILED';

const PLACEHOLDER = {
    loading: 'Loading methods…',
    unavailable: 'Methods unavailable',
    default: 'Search methods…',
} as const;

type MethodSelectorProps = {
    state: MethodOptionsState;
    value: string;
    onChange: (methodId: string) => void;
    onOpen: () => void;
};

type SelectableMethod = MethodOption & { value: string; label: string };

function isMissingReport(state: MethodOptionsState): boolean {
    return state.kind === 'error'
        && state.error instanceof ApiError
        && state.error.code === REPORT_READ_FAILED_CODE;
}

export function MethodSelector({state, value, onChange, onOpen}: MethodSelectorProps) {
    const options: SelectableMethod[] = useMemo(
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

    const hasNoMethods = state.kind === 'ready' && state.options.length === 0;
    if (isMissingReport(state) || hasNoMethods) {
        return null;
    }

    const unavailable = state.kind === 'error';
    const placeholder = state.kind === 'loading'
        ? PLACEHOLDER.loading
        : unavailable ? PLACEHOLDER.unavailable : PLACEHOLDER.default;

    return (
        <div className="flex items-end gap-2">
            <div className="w-105 max-w-full">
                <Combobox
                    items={options}
                    value={selectedOption}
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
                                {PLACEHOLDER.loading}
                            </div>
                        )}
                        {state.kind === 'ready' && <ComboboxEmpty>No methods found.</ComboboxEmpty>}
                        <ComboboxList>
                            {option => (
                                <ComboboxItem
                                    key={option.value}
                                    value={option}
                                    className="min-h-10 items-start whitespace-normal border-b border-border/60 py-2.5 pl-3 pr-10 last:border-b-0"
                                >
                                    <MethodSignatureDisplay
                                        returnTypeName={option.returnTypeName}
                                        paramTypeNames={option.paramTypeNames}
                                        methodName={option.methodName}
                                        signature={option.signature}
                                    />
                                </ComboboxItem>
                            )}
                        </ComboboxList>
                    </ComboboxContent>
                </Combobox>
            </div>
        </div>
    );
}