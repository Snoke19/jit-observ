import {redirect, type RouteObject} from 'react-router';
import App from './App.tsx';
import type {BreadcrumbHandle} from './layout/RouteBreadcrumb.tsx';
import RootErrorBoundary from './layout/RootErrorBoundary.tsx';
import RootLayout from './layout/RootLayout.tsx';
import RouteLoading from './layout/RouteLoading.tsx';
import NotFoundPage from './pages/NotFoundPage.tsx';
import WorkspacesPage from '@/features/workspaces/WorkspacesPage.tsx';
import WorkspacesErrorBoundary from '@/features/workspaces/WorkspacesErrorBoundary.tsx';
import {SessionErrorBoundary} from '@/features/sessions/SessionErrorBoundary.tsx';
import {workspacesLoader} from '@/features/workspaces/workspacesLoader.ts';
import SessionsPage from '@/features/sessions/SessionsPage.tsx';
import {SESSIONS_ROUTE_ID, sessionsLoader, type SessionsLoaderData} from '@/features/sessions/sessionsLoader.ts';
import SessionWorkbenchLayout from '@/features/workbench/overview/SessionWorkbenchLayout.tsx';
import SessionWorkbenchErrorBoundary from '@/features/workbench/overview/SessionWorkbenchErrorBoundary.tsx';
import {SESSION_ROUTE_ID, sessionLoader, type SessionLoaderData,} from '@/features/workbench/overview/sessionLoader.ts';
import {SessionOverviewSection} from '@/features/workbench/overview/SessionOverviewSection.tsx';
import CompilationTimelineSection from '@/features/workbench/compilation-timeline/CompilationTimelineSection.tsx';
import CompilationTimelineErrorBoundary
    from '@/features/workbench/compilation-timeline/CompilationTimelineErrorBoundary.tsx';
import {
    COMPILATION_TIMELINE_ROUTE_ID,
    compilationTimelineLoader
} from '@/features/workbench/compilation-timeline/compilationTimelineLoader.ts';
import HistogramView from '@/features/workbench/histogram/HistogramView.tsx';
import HistogramErrorBoundary from '@/features/workbench/histogram/HistogramErrorBoundary.tsx';
import {HISTOGRAM_ROUTE_ID, histogramLoader} from '@/features/workbench/histogram/histogramLoader.ts';
import MethodsSection from '@/features/workbench/methods/MethodsSection.tsx';
import MethodDetailsSection from '@/features/workbench/methods/details/MethodDetailsSection.tsx';
import MethodsErrorBoundary from '@/features/workbench/methods/MethodsErrorBoundary.tsx';
import MethodDetailsErrorBoundary from '@/features/workbench/methods/details/MethodDetailsErrorBoundary.tsx';

import {METHODS_ROUTE_ID, methodsLoader} from '@/features/workbench/methods/methodsLoader.ts';
import {methodLoader, type MethodLoaderData} from '@/features/workbench/methods/details/methodLoader.ts';
import {shouldRevalidateMethodsPagination, shouldRevalidateMethodsRoute} from './shouldRevalidate.ts';
import {CODE_CACHE_ROUTE_ID, codeCacheLoader} from "@/features/workbench/codecache/codeCacheLoader.ts";
import CodeCacheView from "@/features/workbench/codecache/CodeCacheView.tsx";
import CodeCacheErrorBoundary from "@/features/workbench/codecache/CodeCacheErrorBoundary.tsx";

/**
 * Route tree:
 * - App is the root route element: global providers around the routed tree.
 * - RootLayout is the permanent frame (top bar + content area).
 * - `/workspaces` renders the list from its own loader (workspacesLoader);
 *   the sessions layout route's `sessionsLoader` loads the session list of
 *   the URL workspace and resolves the workspace from the same response's
 *   workspaceName — no workspace-collection request. The index route reads
 *   that loader data via useRouteLoaderData (no loader of its own, so
 *   returning to the list reuses it). Mutations revalidate the active loaders.
 * - RootLayout renders the route-driven breadcrumb (RouteBreadcrumb) from the
 *   `handle.breadcrumb` metadata of the matched routes.
 * - The two deep-link entry routes carry a HydrateFallback for the initial
 *   document load: React Router renders the matched tree down to the first
 *   route with a pending loader and replaces that route's element with its
 *   fallback, so the shell (top bar, breadcrumb) stays visible and the entry
 *   announces what it is loading. Deeper fallbacks are pointless — initial
 *   loaders settle atomically, so only the shallowest pending route's
 *   fallback ever renders. Client-side navigations never render these —
 *   RootLayout shows its progress bar there instead.
 * - The session layout route (no component of its own) wraps the nested
 *   routes; its boundary (SessionErrorBoundary) reports unknown
 *   workspaces and session-list failures for the layout and index route alike.
 * - The session workbench route owns its data loading (sessionLoader) and
 *   error handling (SessionWorkbenchErrorBoundary); the analysis shell renders the
 *   sidebar plus the section routes: the index shows the overview, the
 *   methods section loads its report through methodsLoader when entered and
 *   reports its own failures through MethodsErrorBoundary.
 */
export function appRoutes(): RouteObject[] {
    return [
        {
            path: '/',
            Component: App,
            ErrorBoundary: RootErrorBoundary,
            children: [
                {
                    Component: RootLayout,
                    children: [
                        {
                            index: true,
                            loader: () => redirect('/workspaces'),
                            Component: () => null,
                            HydrateFallback: () => null,
                        },
                        {
                            handle: {
                                breadcrumb: {label: 'WORKSPACES', to: '/workspaces'},
                            } satisfies BreadcrumbHandle,
                            children: [
                                {
                                    path: 'workspaces',
                                    loader: workspacesLoader,
                                    Component: WorkspacesPage,
                                    ErrorBoundary: WorkspacesErrorBoundary,
                                    HydrateFallback: () => <RouteLoading label="Loading workspaces..."/>,
                                },
                                {
                                    path: 'workspaces/:workspaceId/sessions',
                                    id: SESSIONS_ROUTE_ID,
                                    loader: sessionsLoader,
                                    shouldRevalidate: shouldRevalidateMethodsPagination,
                                    ErrorBoundary: SessionErrorBoundary,
                                    HydrateFallback: () => <RouteLoading label="Loading sessions..."/>,
                                    handle: {
                                        breadcrumb: {
                                            label: (data) => data ? `${data.workspace.name}` : null,
                                            to: '/workspaces/:workspaceId/sessions',
                                        },
                                    } satisfies BreadcrumbHandle<SessionsLoaderData>,
                                    children: [
                                        {
                                            index: true,
                                            Component: SessionsPage,
                                        },
                                        {
                                            path: ':sessionId',
                                            id: SESSION_ROUTE_ID,
                                            loader: sessionLoader,
                                            shouldRevalidate: shouldRevalidateMethodsPagination,
                                            Component: SessionWorkbenchLayout,
                                            ErrorBoundary: SessionWorkbenchErrorBoundary,
                                            handle: {
                                                breadcrumb: {
                                                    label: (data) => data?.session?.name ?? null,
                                                    to: '/workspaces/:workspaceId/sessions/:sessionId',
                                                },
                                            } satisfies BreadcrumbHandle<SessionLoaderData>,
                                            children: [
                                                {
                                                    index: true,
                                                    Component: SessionOverviewSection,
                                                },
                                                {
                                                    path: 'compilation-timeline',
                                                    id: COMPILATION_TIMELINE_ROUTE_ID,
                                                    loader: compilationTimelineLoader,
                                                    Component: CompilationTimelineSection,
                                                    ErrorBoundary: CompilationTimelineErrorBoundary,
                                                    handle: {
                                                        breadcrumb: {
                                                            label: 'Compilation Timeline',
                                                            to: '/workspaces/:workspaceId/sessions/:sessionId/compilation-timeline',
                                                        },
                                                    } satisfies BreadcrumbHandle,
                                                },
                                                {
                                                    path: 'methods',
                                                    id: METHODS_ROUTE_ID,
                                                    loader: methodsLoader,
                                                    shouldRevalidate: shouldRevalidateMethodsRoute,
                                                    Component: MethodsSection,
                                                    ErrorBoundary: MethodsErrorBoundary,
                                                    handle: {
                                                        breadcrumb: {
                                                            label: 'Compiled Methods',
                                                            to: '/workspaces/:workspaceId/sessions/:sessionId/methods',
                                                            preserveSearch: true,
                                                        },
                                                    } satisfies BreadcrumbHandle,
                                                    children: [
                                                        {
                                                            path: ':methodId',
                                                            loader: methodLoader,
                                                            Component: MethodDetailsSection,
                                                            ErrorBoundary: MethodDetailsErrorBoundary,
                                                            handle: {
                                                                breadcrumb: {
                                                                    label: (data) => data?.method.methodName ?? null,
                                                                },
                                                            } satisfies BreadcrumbHandle<MethodLoaderData>,
                                                        },
                                                    ],
                                                },
                                                {
                                                    path: 'histogram',
                                                    id: HISTOGRAM_ROUTE_ID,
                                                    loader: histogramLoader,
                                                    Component: HistogramView,
                                                    ErrorBoundary: HistogramErrorBoundary,
                                                    handle: {
                                                        breadcrumb: {
                                                            label: 'Histogram',
                                                            to: '/workspaces/:workspaceId/sessions/:sessionId/histogram',
                                                        },
                                                    } satisfies BreadcrumbHandle,
                                                },
                                                {
                                                    path: 'free-code-cache',
                                                    id: CODE_CACHE_ROUTE_ID,
                                                    loader: codeCacheLoader,
                                                    Component: CodeCacheView,
                                                    ErrorBoundary: CodeCacheErrorBoundary,
                                                    handle: {
                                                        breadcrumb: {
                                                            label: 'Code Cache',
                                                            to: '/workspaces/:workspaceId/sessions/:sessionId/code-cache',
                                                        },
                                                    } satisfies BreadcrumbHandle,
                                                },
                                            ],
                                        },
                                    ],
                                },
                            ],
                        },
                        {
                            path: '*',
                            Component: NotFoundPage,
                        },
                    ],
                },
            ],
        },
    ];
}

