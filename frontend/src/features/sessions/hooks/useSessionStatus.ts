import {
    type ListStatusState,
    resolveListStatus,
    shouldShowListTable
} from "@/components/common/status-panel/list-status.ts";

type UseSessionStatusProps = {
    isEmpty: boolean;
    countSessions: number;
};

export function useSessionStatus({isEmpty, countSessions}: UseSessionStatusProps) {
    const status: ListStatusState = resolveListStatus(
        isEmpty ? {state: 'empty'} : undefined,
        countSessions === 0 ? {state: 'no-results'} : undefined,
    );

    const showTable: boolean = shouldShowListTable(status);

    return {status, showTable};
}
