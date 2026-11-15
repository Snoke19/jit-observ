import {useSessionActions} from '@/features/sessions/hooks/useSessionActions.tsx';
import {useSessionDialog} from '@/features/sessions/hooks/useSessionDialog.ts';
import {useSessionStatus} from '@/features/sessions/hooks/useSessionStatus.ts';
import {ChartNoAxesCombined, FilterX} from 'lucide-react';
import {useNavigate} from 'react-router';
import {Empty, EmptyHeader, EmptyMedia, EmptyTitle} from '@/components/ui/empty.tsx';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {StatusPanel} from '@/components/common/status-panel/StatusPanel.tsx';
import {Button} from '@/components/ui/button.tsx';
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
import {useFilter} from "@/hooks/useFilter.ts";

type SessionTableProps = {
    workspaceId: string;
    sessions: SessionSummary[];
    refreshing?: boolean;
    onOpenSession: (session: SessionSummary) => void;
};

export default function SessionTable({workspaceId, sessions, refreshing = false, onOpenSession}: SessionTableProps) {
    const navigate = useNavigate();
    const {
        filterQuery,
        setFilterQuery,
        visibleItems
    } = useFilter(sessions, (session: SessionSummary): string => session.name ?? '');
    const countSessions = visibleItems.length;
    const {status, showTable} = useSessionStatus({
        isEmpty: sessions.length === 0, countSessions,
    });
    const dialog = useSessionDialog();
    const {handleCreateSubmit, handleDeleteConfirm} = useSessionActions({workspaceId});

    return (
        <>
            <TableCard>
                <SessionToolbar
                    filterValue={filterQuery}
                    onFilterChange={setFilterQuery}
                    countSessions={status.state === 'ready' ? countSessions : 0}
                    refreshing={refreshing}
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
                        <StatusPanel
                            className="rounded-none border-0 bg-transparent shadow-none"
                            role="status"
                            action={
                                <Button variant="outline" onClick={() => setFilterQuery('')}>
                                    <FilterX data-icon="inline-start"/> Clear filter
                                </Button>
                            }
                        >
                            No sessions match your filter.
                        </StatusPanel>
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
                            {visibleItems.map((session) => (
                                <SessionTableRow
                                    key={session.id}
                                    session={session}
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
