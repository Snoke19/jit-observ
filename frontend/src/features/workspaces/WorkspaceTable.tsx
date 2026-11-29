import DeleteWorkspaceDialog from './dialog/DeleteWorkspaceDialog.tsx';
import WorkspaceDialog from './dialog/WorkspaceDialog.tsx';
import {FilterX, FolderIcon, Plus} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {StatusPanel} from '@/components/common/status-panel/StatusPanel.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import FilterToolbar from '@/components/common/toolbar/FilterToolbar.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName
} from '@/components/common/table/table-styles.ts';
import {useWorkspaceActions} from './hooks/useWorkspaceActions.ts';
import {Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle} from '@/components/ui/empty.tsx';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {WorkspaceTableRow} from '@/features/workspaces/WorkspaceTableRow.tsx';
import {useItemDialog} from '@/hooks/useItemDialog.ts';
import {joinSearchParts, useFilter} from '@/hooks/useFilter.ts';
import type {WorkspaceSummary} from '@/lib/api/types.ts';
import {cn} from "cn";

type WorkspaceListProps = {
    workspaces: WorkspaceSummary[];
    refreshing?: boolean;
};

export default function WorkspaceTable({workspaces, refreshing = false}: WorkspaceListProps) {
    const workspaceDialog = useItemDialog<WorkspaceSummary>();
    const deleteDialog = useItemDialog<WorkspaceSummary>();
    const openEdit = (workspace: WorkspaceSummary) => workspaceDialog.open(workspace);

    const {filterQuery, setFilterQuery, visibleItems} = useFilter(
        workspaces, (workspace: WorkspaceSummary) => joinSearchParts(workspace.name, workspace.description)
    );
    const {saveWorkspace, deleteWorkspace} = useWorkspaceActions();

    const hasWorkspaces = workspaces.length > 0;
    const showTable = hasWorkspaces && visibleItems.length > 0;

    return (
        <>
            <TableCard>
                <FilterToolbar
                    filterValue={filterQuery}
                    onFilterChange={setFilterQuery}
                    filterLabel="Filter workspaces"
                    placeholder="Filter workspaces..."
                    countItems={showTable ? visibleItems.length : 0}
                    refreshing={refreshing}
                    action={
                        <Button onClick={() => workspaceDialog.open()}>
                            <Plus data-icon="inline-start"/> Create Workspace
                        </Button>
                    }
                />
                {!hasWorkspaces && (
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
                )}
                {hasWorkspaces && !showTable && (
                    <StatusPanel
                        className="rounded-none border-0 bg-transparent shadow-none"
                        role="status"
                        action={
                            <Button variant="outline" onClick={() => setFilterQuery('')}>
                                <FilterX data-icon="inline-start"/> Clear filter
                            </Button>
                        }
                    >
                        No workspaces match your filter.
                    </StatusPanel>
                )}
                {showTable && (
                    <Table className={`${dataTableClassName} min-w-190`}>
                        <TableHeader className={dataTableHeaderClassName}>
                            <TableRow className="hover:bg-transparent">
                                <TableHead className="w-4/12">Name</TableHead>
                                <TableHead className="w-4/12">Description</TableHead>
                                <TableHead className="w-1/12 text-center">Sessions</TableHead>
                                <TableHead className="w-2/12">Created</TableHead>
                                <TableHead className="w-1/12 text-right">Actions</TableHead>
                            </TableRow>
                        </TableHeader>
                        <TableBody className={cn(
                            dataTableBodyClassName,
                            refreshing && 'opacity-60 transition-opacity pointer-events-none'
                        )}>
                            {visibleItems.map((workspace: WorkspaceSummary) => (
                                <WorkspaceTableRow
                                    key={workspace.id}
                                    workspace={workspace}
                                    onEdit={openEdit}
                                    onDelete={deleteDialog.open}
                                />
                            ))}
                        </TableBody>
                    </Table>
                )}
            </TableCard>

            <WorkspaceDialog
                key={`${workspaceDialog.isOpen}:${workspaceDialog.item?.id ?? 'new'}`}
                open={workspaceDialog.isOpen}
                workspace={workspaceDialog.item}
                onOpenChange={workspaceDialog.setOpen}
                onSubmit={saveWorkspace}
            />

            <DeleteWorkspaceDialog
                open={deleteDialog.isOpen}
                workspace={deleteDialog.item}
                onOpenChange={deleteDialog.setOpen}
                onConfirm={deleteWorkspace}
            />
        </>
    );
}
