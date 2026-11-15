import {Outlet, useLoaderData, useParams} from 'react-router';
import {AnalysisSidebar} from '@/features/workbench/overview/components/AnalysisSidebar.tsx';
import type {AnalysisOutletContext} from './analysis-outlet-context.ts';
import {sessionLoader} from './sessionLoader.ts';
import {ApiError} from "@/lib/api/client.ts";

export default function SessionWorkbench() {
    const {workspaceId, sessionId} = useParams();
    if (!workspaceId || !sessionId) {
        throw new ApiError('INVALID_REQUEST', 'Missing workspace or session id.', 400);
    }

    return (
        <SessionWorkbenchContent
            key={`${workspaceId}:${sessionId}`}
            workspaceId={workspaceId}
            sessionId={sessionId}
        />
    );
}

type SessionWorkbenchContentProps = {
    workspaceId: string;
    sessionId: string;
};

function SessionWorkbenchContent({workspaceId, sessionId}: SessionWorkbenchContentProps) {
    const {session, parser} = useLoaderData<typeof sessionLoader>();

    const outletContext: AnalysisOutletContext = {
        workspaceId,
        sessionId,
        session,
        parser,
    };

    return (
        <div className="flex min-h-0 flex-1 flex-col lg:flex-row">
            <AnalysisSidebar workspaceId={workspaceId} sessionId={sessionId} sessionName={session?.name ?? sessionId}/>
            <main className="min-w-0 flex-1 overflow-auto px-3 py-3 sm:px-4 sm:py-4">
                <div className="mx-auto flex w-full max-w-7xl flex-col gap-4">
                    <Outlet context={outletContext}/>
                </div>
            </main>
        </div>
    );
}
