import {Navigate, Route, Routes} from 'react-router';
import RootLayout from './layout/RootLayout.tsx';
import NotFoundPage from './pages/NotFoundPage.tsx';
import WorkspacesPage from '@/features/workspaces/WorkspacesPage.tsx';
import WorkspaceLayout from '@/features/workspaces/WorkspaceLayout.tsx';
import WorkspacesProvider from '@/features/workspaces/WorkspacesProvider.tsx';
import SessionsPage from '@/features/sessions/SessionsPage.tsx';
import SessionWorkbench from '@/features/workbench/SessionWorkbench.tsx';
import {OverviewSection} from '@/features/workbench/views/OverviewSection.tsx';
import {MethodsSection} from '@/features/methods/MethodsSection.tsx';

/**
 * Route tree:
 * - RootLayout is the permanent frame (top bar + content area).
 * - WorkspacesProvider loads the workspace collection and session cache once
 *   for every /workspaces… route.
 * - WorkspaceLayout resolves the URL workspace for the nested routes and
 *   renders the breadcrumb bar above them.
 * - The session workbench is the analysis shell (sidebar + section routes):
 *   the index shows the overview, each analysis section has its own path.
 */
export function AppRoutes() {
    return (
        <Routes>
            <Route element={<RootLayout/>}>
                <Route index element={<Navigate to="/workspaces" replace/>}/>
                <Route element={<WorkspacesProvider/>}>
                    <Route path="workspaces" element={<WorkspacesPage/>}/>
                    <Route path="workspaces/:workspaceId/sessions" element={<WorkspaceLayout/>}>
                        <Route index element={<SessionsPage/>}/>
                        <Route path=":sessionId" element={<SessionWorkbench/>}>
                            <Route index element={<OverviewSection/>}/>
                            <Route path="methods" element={<MethodsSection/>}/>
                        </Route>
                    </Route>
                </Route>
                <Route path="*" element={<NotFoundPage/>}/>
            </Route>
        </Routes>
    );
}
