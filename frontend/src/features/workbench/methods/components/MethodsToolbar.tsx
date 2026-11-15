import {Search, X} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {InputGroup, InputGroupAddon, InputGroupInput} from '@/components/ui/input-group.tsx';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select.tsx';
import type {CompilerFilter} from '../hooks/useMethodsQuery.ts';

type MethodsToolbarProps = {
    query: string;
    onQueryChange: (value: string) => void;
    compiler: CompilerFilter;
    onCompilerChange: (value: CompilerFilter) => void;
    hasActiveFilters: boolean;
    onClearFilters: () => void;
    countVisible: number;
    countTotal: number;
};

const selectTriggerClassName = 'h-9 w-fit bg-transparent text-xs';


export function MethodsToolbar({
                                   query,
                                   onQueryChange,
                                   compiler,
                                   onCompilerChange,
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

            <FilterSelect
                label="Compiler"
                value={compiler}
                onChange={onCompilerChange}
                options={[
                    {value: 'all', label: 'All compilers'},
                    {value: 'c1', label: 'C1'},
                    {value: 'c2', label: 'C2'},
                    {value: 'c2n', label: 'C2N'},
                    {value: 'osr', label: 'OSR'},
                ]}
            />

            {hasActiveFilters && (
                <Button variant="ghost" size="sm" onClick={onClearFilters}
                        className="text-muted-foreground hover:text-foreground">
                    <X data-icon="inline-start"/> Clear
                </Button>
            )}
        </div>
    );
}

type FilterSelectProps<T extends string> = {
    label: string;
    value: T;
    onChange: (value: T) => void;
    options: Array<{ value: T; label: string }>;
};

function FilterSelect<T extends string>({label, value, onChange, options}: FilterSelectProps<T>) {
    const active = options.find((option) => option.value === value);

    return (
        <Select value={value} onValueChange={(next) => next !== null && onChange(next)}>
            <SelectTrigger className={selectTriggerClassName}>
                <span className="text-muted-foreground">{label}:</span>
                <SelectValue>{active?.label ?? value}</SelectValue>
            </SelectTrigger>
            <SelectContent>
                {options.map((option) => (
                    <SelectItem key={option.value} value={option.value}>
                        {option.label}
                    </SelectItem>
                ))}
            </SelectContent>
        </Select>
    );
}
