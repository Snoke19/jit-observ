/**
 * Shared state machine for simple list screens. Pure data — the component
 * that renders each state lives in ListStatus.tsx (which must stay the only
 * export of its file for react-refresh).
 * There is deliberately no `loading` state: while a navigation loads, React
 * Router keeps the previous page and RootLayout shows its progress bar;
 * full-page loading (hydration fallback, retry-in-flight) renders an inline
 * spinner at those two call sites instead.
 * The error state renders a Retry control only when `onRetry` is provided;
 * leave it undefined for errors a retry cannot fix (e.g. a missing resource).
 */
export type ListStatusState =
    | { state: 'error'; message: string; onRetry?: () => void }
    | { state: 'empty' }
    | { state: 'no-results' }
    | { state: 'ready' };

export function resolveListStatus(...candidates: (ListStatusState | undefined)[]): ListStatusState {
    return candidates.find((candidate) => candidate !== undefined) ?? {state: 'ready'};
}

export function shouldShowListTable(status: ListStatusState): boolean {
    return status.state === 'ready';
}
