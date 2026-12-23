import {useCallback, useId, useRef, useState} from 'react';
import {useLocation, useNavigation, useParams, useSearchParams} from 'react-router';
import {Search, X} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';
import {InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput} from '@/components/ui/input-group.tsx';
import type {PackageOption} from '@/lib/api/types.ts';
import {getMethodPackages} from '@/lib/api/methods.ts';
import {useMethodsFilterCombobox} from '../hooks/useMethodsFilterCombobox.ts';
import {useMethodsFilterParams} from '../hooks/useMethodsFilterParams.ts';
import {PackageSuggestionsPopover} from './PackageSuggestionsPopover.tsx';

type MethodsFilterInputProps = {
    countVisible: number;
};

export function MethodsFilterInput({countVisible}: MethodsFilterInputProps) {
    const location = useLocation();
    const navigation = useNavigation();
    const [, setSearchParams] = useSearchParams();
    const {workspaceId, sessionId} = useParams();

    const search = navigation.location?.search ?? location.search;
    const {
        tokens: selected,
        query: appliedQuery,
        setQuery: onApplyQuery,
        addToken: onSelect,
        removeToken: onRemove,
        clearAll: onClear,
    } = useMethodsFilterParams({search, setSearchParams});

    const [packages, setPackages] = useState<readonly PackageOption[]>([]);
    const [packagesLoading, setPackagesLoading] = useState(false);
    const [packagesLoaded, setPackagesLoaded] = useState(false);
    const packagesRequested = useRef(false);

    const loadPackages = useCallback(() => {
        if (packagesRequested.current || !workspaceId || !sessionId) return;
        packagesRequested.current = true;
        setPackagesLoading(true);
        getMethodPackages(workspaceId, sessionId)
            .then(result => {
                setPackages(result);
                setPackagesLoaded(true);
            })
            .catch(() => {
                packagesRequested.current = false;
            })
            .finally(() => setPackagesLoading(false));
    }, [workspaceId, sessionId]);

    const containerRef = useRef<HTMLDivElement>(null);
    const listBoxId = useId();

    const {
        inputRef,
        draft,
        matches,
        visible,
        highlightIndex,
        popoverOpen,
        close,
        select,
        removePackage,
        handleClear,
        handleQueryChange,
        handleClick,
        handleKeyDown,
    } = useMethodsFilterCombobox({
        appliedQuery, onApplyQuery, packages, packagesLoading, packagesLoaded, selected, onSelect, onRemove, onClear,
    });

    const handleInputClick = () => {
        loadPackages();
        handleClick();
    };

    const handleInputChange = (value: string) => {
        loadPackages();
        handleQueryChange(value);
    };

    return (
        <div ref={containerRef} className="relative w-full min-w-0">
            <InputGroup
                className={`h-auto min-h-9 flex-wrap gap-1.5 px-2 py-1 bg-background ${popoverOpen ? 'border-ring' : ''}`}>
                <InputGroupAddon><Search className="size-3.5 text-muted-foreground"/></InputGroupAddon>
                {selected.map(token => (
                    <Badge key={token} variant="outline"
                           className="min-w-0 max-w-64 rounded-md border-border/70 bg-muted/70 hover:border-border hover:bg-muted">
                        <span className="min-w-0 truncate font-mono text-foreground" title={token}>{token}</span>
                        <button type="button" title={`Remove package ${token}`}
                                className="shrink-0 rounded-sm p-0.5 text-muted-foreground transition-colors
                                hover:bg-background hover:text-foreground focus-visible:outline-none
                                focus-visible:ring-2 focus-visible:ring-ring"
                                onClick={() => removePackage(token)}>
                            <X className="size-3"/>
                        </button>
                    </Badge>
                ))}
                <InputGroupInput
                    ref={inputRef}
                    value={draft}
                    onChange={e => handleInputChange(e.target.value)}
                    onClick={handleInputClick}
                    onKeyDown={handleKeyDown}
                    placeholder="Search or filter by package..."
                    autoComplete="off"
                    spellCheck={false}
                    className="h-6 min-w-32 px-1 font-mono text-xs text-foreground placeholder:font-sans placeholder:text-muted-foreground"
                />
                {(draft !== '' || selected.length > 0) && (
                    <InputGroupButton size="icon-xs" title="Clear filters" onClick={handleClear}>
                        <X/>
                    </InputGroupButton>
                )}
                <InputGroupAddon align="inline-end" className="text-xs">{countVisible}</InputGroupAddon>
            </InputGroup>
            <PackageSuggestionsPopover
                anchorRef={containerRef}
                open={popoverOpen}
                onOpenChange={close}
                loading={packagesLoading}
                matches={matches}
                visible={visible}
                listBoxId={listBoxId}
                highlightIndex={highlightIndex}
                onSelect={select}
            />
        </div>
    );
}
