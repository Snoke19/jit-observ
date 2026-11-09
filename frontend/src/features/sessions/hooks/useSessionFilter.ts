import {useMemo, useState} from 'react';
import type {SessionSummary} from '@/lib/api';

export function useSessionFilter(sessions: SessionSummary[]) {
    const [filterQuery, setFilterQuery] = useState('');

    const visibleSessions = useMemo(() => {
        const query = filterQuery.trim().toLowerCase();

        if (!query) return sessions;

        return sessions.filter((s) => (s.name ?? '').toLowerCase().includes(query));
    }, [sessions, filterQuery]);

    return {filterQuery, setFilterQuery, visibleSessions};
}