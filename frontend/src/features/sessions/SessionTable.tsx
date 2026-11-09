import {useSessionLoader} from '@/features/sessions/hooks/useSessionLoader.ts';
import {useSessionFilter} from '@/features/sessions/hooks/useSessionFilter.ts';
import {useSessionActions} from '@/features/sessions/hooks/useSessionActions.tsx';
import {useSessionDialog} from '@/features/sessions/hooks/useSessionDialog.ts';
import {useSessionStatus} from '@/features/sessions/hooks/useSessionStatus.ts';
import {ChartNoAxesCombined} from 'lucide-react';
import {useNavigate} from 'react-router';
import {Empty, EmptyHeader, EmptyMedia, EmptyTitle} from '@/components/ui/empty.tsx';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName
} from '@/components/common/table/table-styles.ts';
import CreateSessionDialog from './dialog/CreateSessionDialog.tsx';
import DeleteSessionDialog from './dialog/DeleteSessionDialog.tsx';
import SessionTableRow from './SessionTableRow.tsx';
import SessionToolbar from './SessionToolbar.tsx';
import type {SessionSummary} from '@/lib/api';

export type SessionUpdater = | SessionSummary[] | ((previous: SessionSummary[]) => SessionSummary[]);

type SessionTableProps = {
    workspaceId: string;
    sessions: SessionSummary[];
    onSessionsChange: (updater: SessionUpdater) => void;
    onOpenSession: (session: SessionSummary) => void;
};

export default function SessionTable({workspaceId, sessions, onSessionsChange, onOpenSession}: SessionTableProps) {
    const navigate = useNavigate();
    const {loading, loadError, reload} = useSessionLoader(workspaceId, onSessionsChange);
    const {filterQuery, setFilterQuery, visibleSessions} = useSessionFilter(sessions);
    const countSessions = visibleSessions.length;
    const {status, showTable} = useSessionStatus({
        loadError, loading, isEmpty: sessions.length === 0, countSessions, onRetry: reload
    });
    const dialog = useSessionDialog();
    const {handleCreateSubmit, handleDeleteConfirm} = useSessionActions({
        workspaceId, onSessionsChange, reload
    });

    return (
        <>
            <TableCard>
                <SessionToolbar
                    filterValue={filterQuery}
                    onFilterChange={setFilterQuery}
                    countSessions={status.state === 'ready' ? countSessions : 0}
                    onCreateSession={dialog.openCreate}
                />
                <ListStatus
                    status={status}
                    onBack={() => navigate('/workspaces')}
                    emptyContent={
                        <Empty>
                            <EmptyHeader>
                                <EmptyMedia variant="icon">
                                    <ChartNoAxesCombined/>
                                </EmptyMedia>
                                <EmptyTitle>No sessions yet</EmptyTitle>
                            </EmptyHeader>
                        </Empty>
                    }
                    noResultsContent={
                        <div role="status" className="p-6 text-center text-muted-foreground">No sessions found.</div>
                    }
                />
                {showTable && (
                    <Table aria-label="Sessions" className={`${dataTableClassName} min-w-3xl`}>
                        <TableHeader className={dataTableHeaderClassName}>
                            <TableRow className="hover:bg-transparent">
                                <TableHead className="w-3/12">Name</TableHead>
                                <TableHead className="w-2/12">State</TableHead>
                                <TableHead className="w-1/12 text-center">Status</TableHead>
                                <TableHead className="w-4/12">Diagnostics</TableHead>
                                <TableHead className="w-2/12 text-right">Actions</TableHead>
                            </TableRow>
                        </TableHeader>
                        <TableBody className={dataTableBodyClassName}>
                            {visibleSessions.map((session) => (
                                <SessionTableRow
                                    key={session.id}
                                    session={session}
                                    disabled={loading}
                                    onOpen={onOpenSession}
                                    onDelete={dialog.openDelete}
                                />
                            ))}
                        </TableBody>
                    </Table>
                )}
            </TableCard>

            <CreateSessionDialog
                open={dialog.isCreateOpen}
                onOpenChange={dialog.closeCreate}
                onSubmit={handleCreateSubmit}
            />

            <DeleteSessionDialog
                open={dialog.deletingSession !== null}
                session={dialog.deletingSession}
                onOpenChange={(open) => !open && dialog.closeDelete()}
                onConfirm={handleDeleteConfirm}
            />
        </>
    );
}
