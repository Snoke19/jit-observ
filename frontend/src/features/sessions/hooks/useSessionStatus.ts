import {resolveListStatus, shouldShowListTable} from '@/components/common/status-panel/list-status.ts';

type UseSessionStatusProps = {
    loading: boolean;
    isEmpty: boolean;
    countSessions: number;
};

/** Resolves the session list's display state. Pure state — no JSX. */
export function useSessionStatus({loading, isEmpty, countSessions}: UseSessionStatusProps) {
    const status = resolveListStatus(
        loading ? {state: 'loading', loadingText: 'Loading Sessions...'} : undefined,
        isEmpty ? {state: 'empty'} : undefined,
        countSessions === 0 ? {state: 'no-results'} : undefined,
    );

    const showTable = shouldShowListTable(status);

    return {status, showTable};
}
