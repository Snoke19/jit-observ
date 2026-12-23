import {type UIEvent, useMemo} from 'react';
import {
    Combobox,
    ComboboxContent,
    ComboboxEmpty,
    ComboboxInput,
    ComboboxItem,
    ComboboxList,
} from '@/components/ui/combobox.tsx';
import {Button} from '@/components/ui/button.tsx';
import {MethodSignatureDisplay} from '@/components/common/MethodSignatureDisplay.tsx';
import {ApiError} from '@/lib/api/client.ts';
import {formatApiRequestError} from '@/lib/api/errors.ts';
import {formatDeclaration} from '@/lib/format.ts';
import type {MethodOption} from '@/lib/api/types.ts';
import type {MethodOptionsState} from '../hooks/useMethodOptions.ts';

const REPORT_READ_FAILED_CODE = 'REPORT_READ_FAILED';
const LOAD_MORE_THRESHOLD_PX = 120;

const PLACEHOLDER = {
    loading: 'Loading methods…',
    unavailable: 'Methods unavailable',
    default: 'Search methods…',
} as const;

type MethodSelectorProps = {
    state: MethodOptionsState;
    search: string;
    selectedMethod: MethodOption | null;
    onSelect: (method: MethodOption | null) => void;
    onSearchChange: (search: string) => void;
    onLoadMore: () => void;
    onOpen: () => void;
};

type SelectableMethod = MethodOption & { value: string; label: string };

function toSelectableMethod(option: MethodOption): SelectableMethod {
    return {
        ...option,
        value: option.methodId,
        label: formatDeclaration(option, {qualifyWithSignature: true}),
    };
}

function isMissingReport(state: MethodOptionsState): boolean {
    return state.kind === 'error'
        && state.error instanceof ApiError
        && state.error.code === REPORT_READ_FAILED_CODE;
}

export function MethodSelector({
                                   state,
                                   search,
                                   selectedMethod,
                                   onSelect,
                                   onSearchChange,
                                   onLoadMore,
                                   onOpen,
                               }: MethodSelectorProps) {
    const options = useMemo(
        () => state.kind === 'ready'
            ? state.options.map(toSelectableMethod)
            : [],
        [state],
    );

    const selectedOption = useMemo(
        () => selectedMethod ? toSelectableMethod(selectedMethod) : null,
        [selectedMethod],
    );

    const hasNoMethods = state.kind === 'ready' && state.total === 0 && search.trim() === '';
    if (isMissingReport(state) || hasNoMethods) {
        return null;
    }

    const unavailable = state.kind === 'error';
    const placeholder = state.kind === 'loading'
        ? PLACEHOLDER.loading
        : unavailable ? PLACEHOLDER.unavailable : PLACEHOLDER.default;
    const loadingMore = state.kind === 'ready' && state.loadingMore;
    const loadMoreError = state.kind === 'ready' ? state.loadMoreError : null;
    const canLoadMore = state.kind === 'ready' && state.hasNext;

    function handleListScroll(event: UIEvent<HTMLDivElement>) {
        if (!canLoadMore || loadingMore || loadMoreError !== null) return;
        const {scrollTop, scrollHeight, clientHeight} = event.currentTarget;
        if (scrollHeight - scrollTop - clientHeight <= LOAD_MORE_THRESHOLD_PX) {
            onLoadMore();
        }
    }

    return (
        <div className="flex items-end gap-2">
            <div className="w-105 max-w-full">
                <Combobox
                    items={options}
                    value={selectedOption}
                    onValueChange={option => onSelect(option)}
                    isItemEqualToValue={(item, selected) => item.value === selected.value}
                    filter={null}
                    onInputValueChange={(inputValue, details) => {
                        if (details.reason === 'none' || details.reason === 'item-press') return;
                        onSearchChange(inputValue);
                    }}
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
                        <ComboboxList onScroll={handleListScroll}>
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
                        {loadingMore && (
                            <div role="status"
                                 className="border-t border-border/60 px-2 py-2 text-center text-xs text-muted-foreground">
                                Loading more methods…
                            </div>
                        )}
                        {loadMoreError !== null && (
                            <div role="alert"
                                 className="flex items-center justify-between gap-2 border-t border-border/60 px-2 py-2 text-xs text-destructive">
                                <span>{formatApiRequestError('Failed to load more methods', loadMoreError)}</span>
                                <Button type="button" size="xs" variant="outline" onClick={onLoadMore}>
                                    Retry
                                </Button>
                            </div>
                        )}
                    </ComboboxContent>
                </Combobox>
            </div>
        </div>
    );
}
