import {useMemo, useState} from 'react';
import {Search} from 'lucide-react';
import {Input} from '@/components/ui/input.tsx';
import {cn} from 'cn';

export function MetadataItem({label, value}: { label: string; value: string }) {
    return (
        <div className="min-w-0">
            <dt className="font-mono text-xs tracking-wider text-muted-foreground uppercase">{label}</dt>
            <dd className="truncate font-mono text-xs text-foreground" title={value}>{value}</dd>
        </div>
    );
}

type InfoListTone = 'default' | 'error' | 'warning';

type InfoListProps = {
    label: string;
    items: string[];
    total?: number;
    tone?: InfoListTone;
};

const infoListToneClassName: Record<InfoListTone, string> = {
    default: 'bg-muted/40 text-muted-foreground',
    error: 'bg-destructive/5 text-destructive',
    warning: 'bg-warning/10 text-warning',
};

export function InfoList({label, items, total = items.length, tone = 'default'}: InfoListProps) {
    const [query, setQuery] = useState('');

    const filteredItems = useMemo(() => {
        const normalizedQuery = query.trim().toLowerCase();
        if (!normalizedQuery) {
            return items;
        }
        return items.filter((item) => item.toLowerCase().includes(normalizedQuery));
    }, [items, query]);

    if (total === 0) {
        return null;
    }

    const showSearch = items.length > 12;

    return (
        <div className="min-w-0">
            <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                {label} ({total})
            </h4>

            {showSearch && (
                <div className="relative mt-2">
                    <Search
                        aria-hidden="true"
                        size={16}
                        className="pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-muted-foreground"
                    />
                    <Input
                        type="search"
                        aria-label={`Filter ${label.toLowerCase()}`}
                        value={query}
                        onChange={(event) => setQuery(event.target.value)}
                        placeholder={`Filter ${label.toLowerCase()}...`}
                        className="h-9 border-transparent bg-muted/50 pl-8"
                    />
                </div>
            )}

            {filteredItems.length > 0 ? (
                <ul
                    className={cn(
                        'mt-2 flex max-h-80 flex-col gap-0.5 overflow-auto rounded-lg p-1.5 font-mono text-xs',
                        infoListToneClassName[tone],
                    )}
                >
                    {filteredItems.map((item, index) => (
                        <li
                            key={`${index}-${item}`}
                            className="rounded-md px-2 py-1 leading-relaxed break-all hover:bg-accent/60 hover:text-accent-foreground"
                        >
                            {item}
                        </li>
                    ))}
                </ul>
            ) : (
                <p role="status" className="mt-2 rounded-lg bg-muted/40 p-3 text-xs text-muted-foreground">
                    No entries match your filter.
                </p>
            )}
        </div>
    );
}
