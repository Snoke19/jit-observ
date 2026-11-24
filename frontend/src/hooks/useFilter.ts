import {useMemo, useState} from "react";

export function joinSearchParts(...parts: Array<string | null | undefined>): string {
    return parts.filter((part) => part?.trim()).join(' ');
}

export function useFilter<T>(items: T[], getSearchText: (item: T) => string | null | undefined) {
    const [filterQuery, setFilterQuery] = useState<string>('');

    const visibleItems: T[] = useMemo((): T[] => {
        const query: string = filterQuery.trim().toLowerCase();

        return query
            ? items.filter((item: T): boolean => (getSearchText(item) ?? '').toLowerCase().includes(query))
            : items;
    }, [items, filterQuery, getSearchText]);

    return {filterQuery, setFilterQuery, visibleItems};
}
