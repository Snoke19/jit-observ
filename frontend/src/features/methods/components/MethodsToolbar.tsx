import {Search, X} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {InputGroup, InputGroupAddon, InputGroupInput} from '@/components/ui/input-group.tsx';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select.tsx';
import {LEVEL_LABELS, METHOD_STATUS_LABELS, type MethodStatus} from '../method-summary.ts';
import type {CompilerFilter, LevelFilter, StatusFilter} from '../hooks/useMethodsQuery.ts';

type MethodsToolbarProps = {
    query: string;
    onQueryChange: (value: string) => void;
    compiler: CompilerFilter;
    onCompilerChange: (value: CompilerFilter) => void;
    levels: number[];
    level: LevelFilter;
    onLevelChange: (value: LevelFilter) => void;
    status: StatusFilter;
    onStatusChange: (value: StatusFilter) => void;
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
                                   levels,
                                   level,
                                   onLevelChange,
                                   status,
                                   onStatusChange,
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
                    aria-label="Search methods"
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
                ariaLabel="Filter by compiler"
                value={compiler}
                onChange={onCompilerChange}
                options={[
                    {value: 'all', label: 'All compilers'},
                    {value: 'c1', label: 'C1'},
                    {value: 'c2', label: 'C2'},
                    {value: 'c2n', label: 'C2N'},
                ]}
            />

            <FilterSelect
                label="Level"
                ariaLabel="Filter by compilation level"
                value={level === 'all' ? 'all' : String(level)}
                onChange={(next) => onLevelChange(next === 'all' ? 'all' : Number(next))}
                options={[
                    {value: 'all', label: 'All levels'},
                    ...levels.map((candidate) => ({
                        value: String(candidate),
                        label: `L${candidate}${LEVEL_LABELS[candidate] ? ` — ${LEVEL_LABELS[candidate]}` : ''}`,
                    })),
                ]}
            />

            <FilterSelect
                label="Status"
                ariaLabel="Filter by lifecycle status"
                value={status}
                onChange={onStatusChange}
                options={[
                    {value: 'all', label: 'All statuses'},
                    ...(['emitted', 'invalidated', 'deoptimized', 'failed', 'unfinished', 'not-emitted'] as MethodStatus[])
                        .map((candidate) => ({value: candidate, label: METHOD_STATUS_LABELS[candidate]})),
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
    ariaLabel: string;
    value: T;
    onChange: (value: T) => void;
    options: Array<{ value: T; label: string }>;
};

function FilterSelect<T extends string>({label, ariaLabel, value, onChange, options}: FilterSelectProps<T>) {
    const active = options.find((option) => option.value === value);

    return (
        <Select value={value} onValueChange={(next) => next !== null && onChange(next)}>
            <SelectTrigger aria-label={ariaLabel} className={selectTriggerClassName}>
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
