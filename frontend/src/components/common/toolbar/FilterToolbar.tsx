import type {ChangeEvent, ReactNode} from 'react';
import {Search} from 'lucide-react';

import {InputGroup, InputGroupAddon, InputGroupInput,} from '@/components/ui/input-group.tsx';

type FilterToolbarProps = {
    filterValue: string;
    onFilterChange: (value: string) => void;
    filterLabel: string;
    placeholder: string;
    countItems: number;
    action: ReactNode;
};

export default function FilterToolbar({
                                          filterValue,
                                          onFilterChange,
                                          filterLabel,
                                          placeholder,
                                          countItems,
                                          action,
                                      }: FilterToolbarProps) {
    return (
        <div className="flex flex-wrap items-center justify-between gap-3 bg-muted/50 px-3 py-3">
            <div className="flex w-full min-w-0 flex-wrap items-center gap-3 sm:w-auto">
                <InputGroup className="w-full sm:w-75">
                    <InputGroupInput
                        value={filterValue}
                        onChange={(e: ChangeEvent<HTMLInputElement>) => onFilterChange(e.target.value)}
                        aria-label={filterLabel}
                        placeholder={placeholder}
                    />
                    <InputGroupAddon>
                        <Search/>
                    </InputGroupAddon>
                    <InputGroupAddon align="inline-end">{`${countItems} results`}</InputGroupAddon>
                </InputGroup>
            </div>
            {action}
        </div>
    );
}
