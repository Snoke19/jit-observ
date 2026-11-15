import {useState} from 'react';
import DeleteWorkspaceDialog from './DeleteWorkspaceDialog.tsx';
import WorkspaceDialog from './WorkspaceDialog.tsx';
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
import {useDeleteWorkspace} from './hooks/useDeleteWorkspace.ts';
import {useWorkspaceSubmissions} from './hooks/useWorkspaceSubmissions.ts';
import {Empty, EmptyHeader, EmptyMedia, EmptyTitle} from '@/components/ui/empty.tsx';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {WorkspaceRow} from '@/features/workspaces/WorkspaceRow.tsx';
import {useFilter} from '@/hooks/useFilter.ts';
import type {WorkspaceSummary} from '@/lib/api/types.ts';

type WorkspaceListProps = {
    workspaces: WorkspaceSummary[];
    refreshing?: boolean;
};

type WorkspaceDialogState =
    | { open: false; workspace: null }
    | { open: true; workspace: WorkspaceSummary | null };

const CLOSED_DIALOG: WorkspaceDialogState = {open: false, workspace: null};

export default function WorkspaceTable({workspaces, refreshing = false}: WorkspaceListProps) {
    const [dialog, setDialog] = useState<WorkspaceDialogState>(CLOSED_DIALOG);
    const [deletingWorkspace, setDeletingWorkspace] = useState<WorkspaceSummary | null>(null);
    const {filterQuery, setFilterQuery, visibleItems} = useFilter(
        workspaces,
        (workspace: WorkspaceSummary): string => `${workspace.name} ${workspace.description ?? ''}`,
    );

    const {handleDialogSubmit} = useWorkspaceSubmissions();
    const {handleDeleteConfirm} = useDeleteWorkspace();

    const openCreate = () => setDialog({open: true, workspace: null});
    const openEdit = (workspace: WorkspaceSummary) => setDialog({open: true, workspace});
    const handleDialogOpenChange = (open: boolean) => setDialog((current) =>
        open ? {open: true, workspace: current.workspace} : CLOSED_DIALOG);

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
                        <Button onClick={openCreate}>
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
                        <TableBody className={dataTableBodyClassName}>
                            {visibleItems.map((workspace: WorkspaceSummary) => (
                                <WorkspaceRow
                                    key={workspace.id}
                                    workspace={workspace}
                                    onEdit={openEdit}
                                    onDelete={setDeletingWorkspace}
                                />
                            ))}
                        </TableBody>
                    </Table>
                )}
            </TableCard>

            <WorkspaceDialog
                open={dialog.open}
                workspace={dialog.workspace}
                onOpenChange={handleDialogOpenChange}
                onSubmit={handleDialogSubmit}
            />

            <DeleteWorkspaceDialog
                open={deletingWorkspace !== null}
                workspace={deletingWorkspace}
                onOpenChange={(open) => {
                    if (!open) {
                        setDeletingWorkspace(null);
                    }
                }}
                onConfirm={handleDeleteConfirm}
            />
        </>
    );
}
