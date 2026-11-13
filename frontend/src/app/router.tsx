import {createBrowserRouter, redirect, type RouteObject} from 'react-router';
import App from './App.tsx';
import RootErrorBoundary from './layout/RootErrorBoundary.tsx';
import RootFallback from './layout/RootFallback.tsx';
import RootLayout from './layout/RootLayout.tsx';
import NotFoundPage from './pages/NotFoundPage.tsx';
import WorkspacesPage from '@/features/workspaces/WorkspacesPage.tsx';
import WorkspaceLayout from '@/features/workspaces/WorkspaceLayout.tsx';
import WorkspacesProvider from '@/features/workspaces/WorkspacesProvider.tsx';
import SessionsPage from '@/features/sessions/SessionsPage.tsx';
import SessionWorkbench from '@/features/workbench/overview/SessionWorkbench.tsx';
import SessionErrorBoundary from '@/features/workbench/overview/SessionErrorBoundary.tsx';
import {SESSION_ROUTE_ID, sessionLoader} from '@/features/workbench/overview/sessionLoader.ts';
import {OverviewSection} from '@/features/workbench/overview/views/OverviewSection.tsx';
import {MethodsSection} from '@/features/workbench/methods/MethodsSection.tsx';

/**
 * Route tree:
 * - App is the root route element: global providers around the routed tree.
 * - RootLayout is the permanent frame (top bar + content area).
 * - WorkspacesProvider is a pathless layout that loads the workspace
 *   collection and keeps the per-workspace session cache for every
 *   /workspaces… route.
 * - WorkspaceLayout resolves the URL workspace for the nested routes and
 *   renders the breadcrumb bar above them.
 * - The session workbench route owns its data loading (sessionLoader) and
 *   error handling (SessionErrorBoundary); the analysis shell renders the
 *   sidebar plus the section routes: the index shows the overview, each
 *   analysis section has its own path.
 * - Workspaces and session lists keep loading through their component-level
 *   hooks to preserve the provider's caching and refresh behavior.
 */
export function appRoutes(): RouteObject[] {
    return [
        {
            path: '/',
            Component: App,
            ErrorBoundary: RootErrorBoundary,
            HydrateFallback: RootFallback,
            children: [
                {
                    Component: RootLayout,
                    children: [
                        {
                            index: true,
                            loader: () => redirect('/workspaces'),
                        },
                        {
                            Component: WorkspacesProvider,
                            children: [
                                {
                                    path: 'workspaces',
                                    Component: WorkspacesPage,
                                },
                                {
                                    path: 'workspaces/:workspaceId/sessions',
                                    Component: WorkspaceLayout,
                                    children: [
                                        {
                                            index: true,
                                            Component: SessionsPage,
                                        },
                                        {
                                            path: ':sessionId',
                                            id: SESSION_ROUTE_ID,
                                            loader: sessionLoader,
                                            Component: SessionWorkbench,
                                            ErrorBoundary: SessionErrorBoundary,
                                            children: [
                                                {
                                                    index: true,
                                                    Component: OverviewSection,
                                                },
                                                {
                                                    path: 'methods',
                                                    Component: MethodsSection,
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

export const router = createBrowserRouter(appRoutes());
