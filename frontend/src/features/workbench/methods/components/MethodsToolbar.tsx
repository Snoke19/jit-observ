import type {ReactNode} from 'react';
import {Search, X} from 'lucide-react';
import {InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput} from '@/components/ui/input-group.tsx';

type MethodsToolbarProps = {
    query: string;
    onQueryChange: (value: string) => void;
    countVisible: number;
    countTotal: number;
    children?: ReactNode;
};

export function MethodsToolbar({
                                   query,
                                   onQueryChange,
                                   countVisible,
                                   countTotal,
                                   children,
                               }: MethodsToolbarProps) {
    return (
        <div className="flex flex-wrap items-center gap-2 bg-muted/50 px-3 py-3">
            {children}
            <InputGroup className="ml-auto h-9 w-full sm:w-75">
                <InputGroupInput
                    value={query}
                    onChange={(event) => onQueryChange(event.target.value)}
                    placeholder="Search..."
                    className="placeholder:text-xs"
                />
                <InputGroupAddon>
                    <Search/>
                </InputGroupAddon>
                {query !== '' && (
                    <InputGroupButton
                        size="icon-xs"
                        aria-label="Clear search"
                        title="Clear search"
                        onClick={() => onQueryChange('')}
                    >
                        <X/>
                    </InputGroupButton>
                )}
                <InputGroupAddon align="inline-end" className="text-xs">
                    {countVisible === countTotal ? `${countTotal}` : `${countVisible} / ${countTotal}`}
                </InputGroupAddon>
            </InputGroup>
        </div>
    );
}
