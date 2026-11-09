import {useMemo, useState} from 'react';
import type {WorkspaceSummary} from '@/lib/api';

export type UseWorkspaceFilterResult = {
    filterQuery: string;
    setFilterQuery: (query: string) => void;
    visibleWorkspaces: WorkspaceSummary[];
};

export function useWorkspaceFilter(workspaces: WorkspaceSummary[]): UseWorkspaceFilterResult {
    const [filterQuery, setFilterQuery] = useState('');

    const visibleWorkspaces = useMemo(() => {
        const query = filterQuery.trim().toLowerCase();
        return query
            ? workspaces.filter(
                (workspace) =>
                    workspace.name.toLowerCase().includes(query) ||
                    (workspace.description ?? '').toLowerCase().includes(query),
            )
            : workspaces;
    }, [workspaces, filterQuery]);

    return {filterQuery, setFilterQuery, visibleWorkspaces};
}
