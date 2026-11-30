import {memo} from 'react';
import {Folder, Pencil, Trash2} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {TableCell, TableRow} from '@/components/ui/table.tsx';
import {formatLocalTimestamp} from '@/lib/format.ts';
import {useTableRowNavigation} from '@/hooks/useTableRowNavigation.ts';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import type {WorkspaceSummary} from '@/lib/api/types.ts';

type WorkspaceRowProps = {
    workspace: WorkspaceSummary;
    onEdit: (workspace: WorkspaceSummary) => void;
    onDelete: (workspace: WorkspaceSummary) => void;
};

export const WorkspaceTableRow = memo(function WorkspaceTableRow({workspace, onEdit, onDelete}: WorkspaceRowProps) {
    const handleRowClick = useTableRowNavigation(sessionPath(workspace.id));

    return (
        <TableRow onClick={handleRowClick} className="cursor-pointer transition-colors">
            <TableCell className="font-mono text-xs font-semibold text-foreground">
                <div className="flex min-w-0 items-center gap-1">
                    <Folder size={18} className="shrink-0 text-primary"/>
                    <span className="break-all">{workspace.name}</span>
                </div>
            </TableCell>
            <TableCell className="text-xs text-muted-foreground">
                <div className="break-all">{workspace.description ?? ''}</div>
            </TableCell>
            <TableCell className="text-center font-mono text-xs text-foreground">
                {workspace.sessionCount}
            </TableCell>
            <TableCell className="font-mono text-xs text-muted-foreground">
                {formatLocalTimestamp(workspace.createdAt)}
            </TableCell>
            <TableCell className="text-right">
                <div className="flex items-center justify-end gap-1">
                    <Button size="icon"
                            variant="ghost"
                            title="Edit Workspace"
                            aria-label="Edit Workspace"
                            className="hover:bg-warning/10 hover:text-warning"
                            onClick={(e) => {
                                e.stopPropagation();
                                onEdit(workspace);
                            }}>
                        <Pencil/>
                    </Button>
                    <Button size="icon"
                            variant="ghost"
                            title="Delete Workspace"
                            aria-label="Delete Workspace"
                            className="hover:bg-destructive/10 hover:text-destructive"
                            onClick={(e) => {
                                e.stopPropagation();
                                onDelete(workspace);
                            }}>
                        <Trash2/>
                    </Button>
                </div>
            </TableCell>
        </TableRow>
    );
});