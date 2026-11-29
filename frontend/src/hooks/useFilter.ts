import {useMemo, useRef, useState} from "react";

export function joinSearchParts(...parts: Array<string | null | undefined>): string {
    return parts.filter((part) => part?.trim()).join(' ');
}

export function useFilter<T>(items: T[], getSearchText: (item: T) => string | null | undefined) {
    const [filterQuery, setFilterQuery] = useState<string>('');

    const getSearchTextRef = useRef(getSearchText);
    getSearchTextRef.current = getSearchText;

    const visibleItems: T[] = useMemo((): T[] => {
        const query: string = filterQuery.trim().toLowerCase();

        return query
            ? items.filter((item: T): boolean => (getSearchTextRef.current(item) ?? '').toLowerCase().includes(query))
            : items;
    }, [items, filterQuery]);

    return {filterQuery, setFilterQuery, visibleItems};
}
