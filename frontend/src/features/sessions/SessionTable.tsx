import {useState} from 'react';
import {useSessionActions} from '@/features/sessions/hooks/useSessionActions.ts';
import {ChartNoAxesCombined, FilterX, Plus} from 'lucide-react';
import {Empty, EmptyHeader, EmptyMedia, EmptyTitle} from '@/components/ui/empty.tsx';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {StatusPanel} from '@/components/common/status-panel/StatusPanel.tsx';
import {Button} from '@/components/ui/button.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import FilterToolbar from '@/components/common/toolbar/FilterToolbar.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName
} from '@/components/common/table/table-styles.ts';
import CreateSessionDialog from './dialog/CreateSessionDialog.tsx';
import DeleteSessionDialog from './dialog/DeleteSessionDialog.tsx';
import SessionTableRow from './SessionTableRow.tsx';
import {useFilter} from '@/hooks/useFilter.ts';
import type {SessionSummary} from '@/lib/api/types.ts';

type SessionTableProps = {
    workspaceId: string;
    sessions: SessionSummary[];
    refreshing?: boolean;
    onOpenSession: (session: SessionSummary) => void;
};

export default function SessionTable({workspaceId, sessions, refreshing = false, onOpenSession}: SessionTableProps) {
    const [isCreateOpen, setIsCreateOpen] = useState(false);
    const [deletingSession, setDeletingSession] = useState<SessionSummary | null>(null);
    const {
        filterQuery,
        setFilterQuery,
        visibleItems
    } = useFilter(sessions, (session: SessionSummary): string => session.name ?? '');

    const countSessions = visibleItems.length;
    const hasSessions = sessions.length > 0;
    const showTable = hasSessions && countSessions > 0;
    const {handleCreateSubmit, handleDeleteConfirm} = useSessionActions({workspaceId});

    return (
        <>
            <TableCard>
                <FilterToolbar
                    filterValue={filterQuery}
                    onFilterChange={setFilterQuery}
                    filterLabel="Filter sessions"
                    placeholder="Filter sessions..."
                    countItems={showTable ? countSessions : 0}
                    refreshing={refreshing}
                    action={
                        <Button onClick={() => setIsCreateOpen(true)}>
                            <Plus data-icon="inline-start"/> New Session
                        </Button>
                    }
                />
                {!hasSessions && (
                    <Empty>
                        <EmptyHeader>
                            <EmptyMedia variant="icon">
                                <ChartNoAxesCombined/>
                            </EmptyMedia>
                            <EmptyTitle>No sessions yet</EmptyTitle>
                        </EmptyHeader>
                    </Empty>
                )}
                {hasSessions && !showTable && (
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
                )}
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
                                    onDelete={setDeletingSession}
                                />
                            ))}
                        </TableBody>
                    </Table>
                )}
            </TableCard>

            <CreateSessionDialog
                open={isCreateOpen}
                onOpenChange={setIsCreateOpen}
                onSubmit={handleCreateSubmit}
            />

            <DeleteSessionDialog
                open={deletingSession !== null}
                session={deletingSession}
                onOpenChange={(open) => !open && setDeletingSession(null)}
                onConfirm={handleDeleteConfirm}
            />
        </>
    );
}
