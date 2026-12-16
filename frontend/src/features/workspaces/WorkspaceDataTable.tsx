import {memo} from 'react';
import {FolderIcon, Plus} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {DataTableCard} from '@/components/common/table/DataTableCard.tsx';
import {Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle} from '@/components/ui/empty.tsx';
import {TableHead} from '@/components/ui/table.tsx';
import {WorkspaceTableRow} from '@/features/workspaces/WorkspaceTableRow.tsx';
import {joinSearchParts} from '@/hooks/useFilter.ts';
import type {WorkspaceSummary} from '@/lib/api/types.ts';

type WorkspaceDataTableProps = {
    workspaces: WorkspaceSummary[];
    refreshing: boolean;
    onCreate: () => void;
    onEdit: (workspace: WorkspaceSummary) => void;
    onDelete: (workspace: WorkspaceSummary) => void;
};

export const WorkspaceDataTable = memo(function WorkspaceDataTable({
                                                                       workspaces,
                                                                       refreshing,
                                                                       onCreate,
                                                                       onEdit,
                                                                       onDelete,
                                                                   }: WorkspaceDataTableProps) {
    return (
        <DataTableCard
            items={workspaces}
            getSearchText={(workspace) => joinSearchParts(workspace.name, workspace.description)}
            filterLabel="Filter workspaces"
            filterPlaceholder="Filter workspaces..."
            action={
                <Button onClick={onCreate}>
                    <Plus data-icon="inline-start"/> Create Workspace
                </Button>
            }
            empty={
                <Empty>
                    <EmptyHeader>
                        <EmptyMedia variant="icon">
                            <FolderIcon/>
                        </EmptyMedia>
                        <EmptyTitle>No workspaces yet</EmptyTitle>
                        <EmptyDescription>
                            Workspaces group related diagnostic sessions and analysis reports.
                            Create your first one to get started.
                        </EmptyDescription>
                    </EmptyHeader>
                </Empty>
            }
            filteredEmptyText="No workspaces match your filter."
            refreshing={refreshing}
            tableClassName="min-w-190"
            columns={
                <>
                    <TableHead className="w-4/12">Name</TableHead>
                    <TableHead className="w-4/12">Description</TableHead>
                    <TableHead className="w-1/12 text-center">Sessions</TableHead>
                    <TableHead className="w-2/12">Created</TableHead>
                    <TableHead className="w-1/12 text-right">Actions</TableHead>
                </>
            }
            renderRow={(workspace) => (
                <WorkspaceTableRow
                    key={workspace.id}
                    workspace={workspace}
                    onEdit={onEdit}
                    onDelete={onDelete}
                />
            )}
        />
    );
});
