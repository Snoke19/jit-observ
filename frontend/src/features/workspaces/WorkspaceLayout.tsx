import {Outlet, useLoaderData, useNavigate, useRevalidator, useRouteError} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {useSessionRouteData} from '@/features/workbench/overview/sessionLoader.ts';
import {formatApiRequestError} from '@/lib/api';
import {
    type WorkspaceContextLoaderData,
    WorkspaceNotFoundError,
    WorkspaceResolveError
} from '@/features/sessions/sessionsLoader.ts';
import {WorkspaceBreadcrumb} from './WorkspaceBreadcrumb.tsx';
import * as React from "react";

export default function WorkspaceLayout() {
    const {workspace} = useLoaderData() as WorkspaceContextLoaderData;
    const sessionName = useSessionRouteData()?.session?.name ?? null;

    return (
        <div className="flex min-h-0 flex-1 flex-col">
            <div className="border-b bg-muted/50 px-4 py-2 font-mono text-xs">
                <WorkspaceBreadcrumb workspace={workspace} sessionName={sessionName}/>
            </div>
            <Outlet/>
        </div>
    );
}

export function WorkspaceLayoutErrorBoundary() {
    const navigate = useNavigate();
    const {revalidate} = useRevalidator();
    const error = useRouteError();

    const goToWorkspaces = () => navigate('/workspaces');

    if (error instanceof WorkspaceNotFoundError) {
        return (
            <ErrorContainer>
                <ListStatus
                    status={{state: 'error', message: 'Workspace not found.', onRetry: () => undefined}}
                    showRetry={false}
                    onBack={goToWorkspaces}
                />
            </ErrorContainer>
        );
    }

    const workspaceFailure = error instanceof WorkspaceResolveError;

    return (
        <ErrorContainer>
            <ListStatus
                status={{
                    state: 'error',
                    message: formatApiRequestError(
                        workspaceFailure ? 'Failed to load workspace' : 'Failed to load sessions',
                        workspaceFailure ? error.cause : error,
                    ),
                    onRetry: revalidate,
                }}
                onBack={goToWorkspaces}
            />
        </ErrorContainer>
    );
}


function ErrorContainer({children}: { children: React.ReactNode }) {
    return (
        <div className="flex min-h-0 flex-1 items-center justify-center p-4">
            {children}
        </div>
    );
}