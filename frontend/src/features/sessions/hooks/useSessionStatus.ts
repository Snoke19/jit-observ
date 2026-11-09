import {resolveListStatus, shouldShowListTable} from '@/components/common/status-panel/list-status.ts';

type UseSessionStatusProps = {
    loadError: string | null;
    loading: boolean;
    isEmpty: boolean;
    countSessions: number;
    onRetry: () => void;
};

/** Resolves the session list's display state. Pure state — no JSX. */
export function useSessionStatus({loadError, loading, isEmpty, countSessions, onRetry}: UseSessionStatusProps) {
    const status = resolveListStatus(
        loading ? {state: 'loading', loadingText: 'Loading Sessions...'} : undefined,
        loadError ? {state: 'error', message: loadError, onRetry} : undefined,
        isEmpty ? {state: 'empty'} : undefined,
        countSessions === 0 ? {state: 'no-results'} : undefined,
    );

    const showTable = shouldShowListTable(status);

    return {status, showTable};
}
