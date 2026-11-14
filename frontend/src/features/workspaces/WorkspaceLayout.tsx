import {Outlet, useNavigate, useRevalidator, useRouteError} from 'react-router';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {formatApiRequestError} from '@/lib/api';
import {WorkspaceNotFoundError} from '@/features/sessions/sessionsLoader.ts';
import * as React from "react";

export default function WorkspaceLayout() {
    return (
        <div className="flex min-h-0 flex-1 flex-col">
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

    return (
        <ErrorContainer>
            <ListStatus
                status={{
                    state: 'error',
                    message: formatApiRequestError('Failed to load sessions', error),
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