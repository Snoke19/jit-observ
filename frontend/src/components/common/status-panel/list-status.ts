/**
 * Shared state machine for simple list screens. Pure data — the components
 * that render each state live in ListStatus / the list screens themselves.
 */
export type ListStatusState =
    | { state: 'loading'; loadingText: string }
    | { state: 'error'; message: string; onRetry: () => void }
    | { state: 'empty' }
    | { state: 'no-results' }
    | { state: 'ready' };

/** First defined candidate wins; pass candidates in priority order. */
export function resolveListStatus(...candidates: (ListStatusState | undefined)[]): ListStatusState {
    return candidates.find((candidate) => candidate !== undefined) ?? {state: 'ready'};
}

export function shouldShowListTable(status: ListStatusState): boolean {
    return status.state === 'ready';
}
