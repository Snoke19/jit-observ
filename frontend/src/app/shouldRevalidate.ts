import {matchPath, type ShouldRevalidateFunctionArgs} from 'react-router';

const METHODS_ROUTE_PATH = '/workspaces/:workspaceId/sessions/:sessionId/methods';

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

    // Pathname change (entering/leaving Methods or method details): keep default.
    if (currentUrl.pathname !== nextUrl.pathname) return defaultShouldRevalidate;

    // Unchanged query: identical URL (explicit same-URL revalidation) or a
    // hash-only change. Keep the default so neither hits the Methods branch.
    if (currentUrl.search === nextUrl.search) return defaultShouldRevalidate;

    // Query-only change on the exact Methods route: skip parent revalidation.
    if (matchPath(METHODS_ROUTE_PATH, nextUrl.pathname) !== null) return false;

    return defaultShouldRevalidate;
}