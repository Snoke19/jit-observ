import {useCallback, useState} from 'react';
import type {WorkspaceSummary} from '@/lib/api';
import DeleteWorkspaceDialog from './DeleteWorkspaceDialog.tsx';
import WorkspaceDialog from './WorkspaceDialog.tsx';
import {FilterX, FolderIcon} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {StatusPanel} from '@/components/common/status-panel/StatusPanel.tsx';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName
} from '@/components/common/table/table-styles.ts';
import {resolveListStatus, shouldShowListTable} from '@/components/common/status-panel/list-status.ts';
import WorkspaceToolbar from './WorkspaceToolbar.tsx';
import {useDeleteWorkspace} from './hooks/useDeleteWorkspace.ts';
import {useWorkspaceDialogState} from './hooks/useWorkspaceDialogState.ts';
import {useWorkspaceFilter} from './hooks/useWorkspaceFilter.ts';
import {useWorkspaceSubmissions, type WorkspaceUpdater} from './hooks/useWorkspaceSubmissions.ts';
import {Empty, EmptyHeader, EmptyMedia, EmptyTitle} from "@/components/ui/empty.tsx";
import {Table, TableBody, TableHead, TableHeader, TableRow} from "@/components/ui/table.tsx";
import {WorkspaceRow} from "@/features/workspaces/WorkspaceRow.tsx";

type WorkspaceListProps = {
    workspaces: WorkspaceSummary[];
    onWorkspacesChange: (updater: WorkspaceUpdater) => void;
    loading: boolean;
    loadError: string | null;
    onRetry: () => void;
    onDeleted?: (workspace: WorkspaceSummary) => void | Promise<void>;
    onOpenWorkspace: (workspace: WorkspaceSummary) => void;
};

export default function WorkspaceTable({
                                           workspaces,
                                           onWorkspacesChange,
                                           loading,
                                           loadError,
                                           onRetry,
                                           onDeleted,
                                           onOpenWorkspace,
                                       }: WorkspaceListProps) {

    const [deletingWorkspace, setDeletingWorkspace] = useState<WorkspaceSummary | null>(null);
    const dialog = useWorkspaceDialogState();
    const {filterQuery, setFilterQuery, visibleWorkspaces} = useWorkspaceFilter(workspaces);

    const {handleDialogSubmit} = useWorkspaceSubmissions({
        setWorkspaces: onWorkspacesChange,
    });

    const closeDeletedWorkspace = useCallback((id: string) => {
        setDeletingWorkspace((current) => current?.id === id ? null : current);
    }, []);

    const {handleDeleteConfirm} = useDeleteWorkspace({
        setWorkspaces: onWorkspacesChange,
        onDeleted,
        onDeleteSuccess: closeDeletedWorkspace,
        clearDialogWorkspace: dialog.clearWorkspace,
    });

    const status = resolveListStatus(
        loading ? {state: 'loading', loadingText: 'Loading Workspaces...'} : undefined,
        loadError ? {state: 'error', message: loadError, onRetry} : undefined,
        workspaces.length === 0 ? {state: 'empty'} : undefined,
        visibleWorkspaces.length === 0 ? {state: 'no-results'} : undefined,
    );

    const showTable = shouldShowListTable(status);

    return (
        <>
            <TableCard>
                <WorkspaceToolbar
                    filterValue={filterQuery}
                    onFilterChange={setFilterQuery}
                    countWorkspaces={status.state === 'ready' ? visibleWorkspaces.length : 0}
                    onCreateWorkspace={dialog.openCreate}
                />
                <ListStatus
                    status={status}
                    emptyContent={
                        <Empty>
                            <EmptyHeader>
                                <EmptyMedia variant="icon">
                                    <FolderIcon/>
                                </EmptyMedia>
                                <EmptyTitle>No workspaces yet</EmptyTitle>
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
                            No workspaces match your filter.
                        </StatusPanel>
                    }
                />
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
                            {visibleWorkspaces.map((workspace) => (
                                <WorkspaceRow
                                    key={workspace.id}
                                    workspace={workspace}
                                    onOpen={onOpenWorkspace}
                                    onEdit={dialog.openEdit}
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
                onOpenChange={dialog.handleOpenChange}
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
