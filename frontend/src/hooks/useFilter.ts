import {useMemo, useState} from "react";

export function useFilter<T>(items: T[], getSearchText: (item: T) => string) {
    const [filterQuery, setFilterQuery] = useState<string>('');

    const visibleItems: T[] = useMemo((): T[] => {
        const query: string = filterQuery.trim().toLowerCase();

        return query
            ? items.filter((item: T): boolean => getSearchText(item).toLowerCase().includes(query))
            : items;
    }, [items, filterQuery, getSearchText]);

    return {filterQuery, setFilterQuery, visibleItems};
}