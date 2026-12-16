import {memo} from 'react';
import {ChartNoAxesCombined, Plus} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {DataTableCard} from '@/components/common/table/DataTableCard.tsx';
import {Empty, EmptyHeader, EmptyMedia, EmptyTitle} from '@/components/ui/empty.tsx';
import {TableHead} from '@/components/ui/table.tsx';
import SessionTableRow from './SessionTableRow.tsx';
import type {SessionSummary} from '@/lib/api/types.ts';

type SessionDataTableProps = {
    workspaceId: string;
    sessions: SessionSummary[];
    refreshing: boolean;
    onCreate: () => void;
    onDelete: (session: SessionSummary) => void;
};

export const SessionDataTable = memo(function SessionDataTable({
                                                                   workspaceId,
                                                                   sessions,
                                                                   refreshing,
                                                                   onCreate,
                                                                   onDelete,
                                                               }: SessionDataTableProps) {
    return (
        <DataTableCard
            items={sessions}
            getSearchText={(session) => session.name}
            filterLabel="Filter sessions"
            filterPlaceholder="Filter sessions..."
            action={
                <Button onClick={onCreate}>
                    <Plus data-icon="inline-start"/> New Session
                </Button>
            }
            empty={
                <Empty>
                    <EmptyHeader>
                        <EmptyMedia variant="icon">
                            <ChartNoAxesCombined/>
                        </EmptyMedia>
                        <EmptyTitle>No sessions yet</EmptyTitle>
                    </EmptyHeader>
                </Empty>
            }
            filteredEmptyText="No sessions match your filter."
            refreshing={refreshing}
            tableClassName="min-w-3xl"
            ariaLabel="Sessions"
            columns={
                <>
                    <TableHead className="w-3/12">Name</TableHead>
                    <TableHead className="w-2/12">State</TableHead>
                    <TableHead className="w-1/12 text-center">Status</TableHead>
                    <TableHead className="w-4/12">Diagnostics</TableHead>
                    <TableHead className="w-2/12 text-right">Actions</TableHead>
                </>
            }
            renderRow={(session) => (
                <SessionTableRow
                    key={session.id}
                    session={session}
                    workspaceId={workspaceId}
                    onDelete={onDelete}
                />
            )}
        />
    );
});
