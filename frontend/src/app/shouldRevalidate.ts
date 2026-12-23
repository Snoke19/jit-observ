import {matchPath, type ShouldRevalidateFunctionArgs} from 'react-router';

// Query-only changes on these exact routes only affect their own loaders.
const QUERY_ROUTE_PATHS = [
    '/workspaces/:workspaceId/sessions/:sessionId/methods',
    '/workspaces/:workspaceId/sessions/:sessionId/histogram',
];

export function shouldRevalidateMethodsPagination({
                                                      currentUrl,
                                                      nextUrl,
                                                      formMethod,
                                                      formData,
                                                      json,
                                                      text,
                                                      actionResult,
                                                      actionStatus,
                                                      defaultShouldRevalidate,
                                                  }: ShouldRevalidateFunctionArgs): boolean {
    if (!defaultShouldRevalidate) return false;

    const isMutation =
        formMethod !== undefined ||
        formData !== undefined ||
        json !== undefined ||
        text !== undefined ||
        actionResult !== undefined ||
        actionStatus !== undefined;
    if (isMutation) return defaultShouldRevalidate;

    // Entering/leaving a method-details child does not change any ancestor
    // loader data for the same workspace and session.
    if (isMethodDetailsNavigation(currentUrl, nextUrl)) return false;

    // Other pathname changes retain React Router's default behavior.
    if (currentUrl.pathname !== nextUrl.pathname) return defaultShouldRevalidate;

    // Unchanged query: identical URL (explicit same-URL revalidation) or a
    // hash-only change. Keep the default so neither hits the Methods branch.
    if (currentUrl.search === nextUrl.search) return defaultShouldRevalidate;

    // Query-only change on the exact Methods or Histogram route: skip parent revalidation.
    if (QUERY_ROUTE_PATHS.some(path => matchPath(path, nextUrl.pathname) !== null)) return false;

    return defaultShouldRevalidate;
}

const METHODS_WITH_DETAILS_ROUTE_PATH =
    '/workspaces/:workspaceId/sessions/:sessionId/methods/:methodId?';

function isMethodDetailsNavigation(currentUrl: URL, nextUrl: URL): boolean {
    if (currentUrl.search !== nextUrl.search || currentUrl.pathname === nextUrl.pathname) return false;

    const currentMatch = matchPath(METHODS_WITH_DETAILS_ROUTE_PATH, currentUrl.pathname);
    const nextMatch = matchPath(METHODS_WITH_DETAILS_ROUTE_PATH, nextUrl.pathname);
    return !!currentMatch &&
        !!nextMatch &&
        currentMatch.params.workspaceId === nextMatch.params.workspaceId &&
        currentMatch.params.sessionId === nextMatch.params.sessionId;
}

/**
 * The Methods loader owns the table data, which remains mounted while its
 * method-details child route is active. Opening or closing that child must
 * not reload the table datasets for the same workspace and session.
 */
export function shouldRevalidateMethodsRoute({
                                                 currentUrl,
                                                 nextUrl,
                                                 formMethod,
                                                 formData,
                                                 json,
                                                 text,
                                                 actionResult,
                                                 actionStatus,
                                                 defaultShouldRevalidate,
                                             }: ShouldRevalidateFunctionArgs): boolean {
    if (!defaultShouldRevalidate) return false;

    const isMutation =
        formMethod !== undefined ||
        formData !== undefined ||
        json !== undefined ||
        text !== undefined ||
        actionResult !== undefined ||
        actionStatus !== undefined;
    if (isMutation) return defaultShouldRevalidate;

    // Search/filter/pagination changes and explicit same-URL revalidation
    // must still reload the Methods data.
    if (currentUrl.search !== nextUrl.search) return defaultShouldRevalidate;
    if (currentUrl.pathname === nextUrl.pathname) return defaultShouldRevalidate;

    if (isMethodDetailsNavigation(currentUrl, nextUrl)) return false;

    return defaultShouldRevalidate;
}
