import {Search, X} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {InputGroup, InputGroupAddon, InputGroupInput} from '@/components/ui/input-group.tsx';

type MethodsToolbarProps = {
    query: string;
    onQueryChange: (value: string) => void;
    hasActiveFilters: boolean;
    onClearFilters: () => void;
    countVisible: number;
    countTotal: number;
};

export function MethodsToolbar({
                                   query,
                                   onQueryChange,
                                   hasActiveFilters,
                                   onClearFilters,
                                   countVisible,
                                   countTotal,
                               }: MethodsToolbarProps) {
    return (
        <div className="flex flex-wrap items-center gap-2 bg-muted/50 px-3 py-3">
            <InputGroup className="w-full sm:w-75">
                <InputGroupInput
                    value={query}
                    onChange={(event) => onQueryChange(event.target.value)}
                    placeholder="Search method or class..."
                />
                <InputGroupAddon>
                    <Search/>
                </InputGroupAddon>
                <InputGroupAddon align="inline-end">
                    {countVisible === countTotal ? `${countTotal}` : `${countVisible} / ${countTotal}`}
                </InputGroupAddon>
            </InputGroup>

            {hasActiveFilters && (
                <Button variant="ghost" size="sm" onClick={onClearFilters}
                        className="text-muted-foreground hover:text-foreground">
                    <X data-icon="inline-start"/> Clear
                </Button>
            )}
        </div>
    );
}