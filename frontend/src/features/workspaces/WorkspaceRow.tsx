import type {MouseEvent} from 'react';
import {memo} from 'react';
import {ExternalLink, Folder, Pencil, Trash2} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';
import {TableCell, TableRow} from '@/components/ui/table.tsx';
import {formatLocalTimestamp} from '@/lib/format.ts';
import type {WorkspaceSummary} from "@/lib/api/types.ts";

type WorkspaceRowProps = {
    workspace: WorkspaceSummary;
    onOpen: (workspace: WorkspaceSummary) => void;
    onEdit: (workspace: WorkspaceSummary) => void;
    onDelete: (workspace: WorkspaceSummary) => void;
};

export const WorkspaceRow = memo(function WorkspaceRow({workspace, onOpen, onEdit, onDelete}: WorkspaceRowProps) {

    const handleRowClick = () => onOpen(workspace);
    const handleOpenClick = (event: MouseEvent<HTMLButtonElement>) => {
        event.stopPropagation();
        onOpen(workspace);
    };

    const handleEditClick = (event: MouseEvent<HTMLButtonElement>) => {
        event.stopPropagation();
        onEdit(workspace);
    };

    const handleDeleteClick = (event: MouseEvent<HTMLButtonElement>) => {
        event.stopPropagation();
        onDelete(workspace);
    };

    return (
        <TableRow onClick={handleRowClick} className="cursor-pointer transition-colors">
            <TableCell className="font-mono text-xs font-semibold text-foreground">
                <div className="flex min-w-0 items-center gap-1">
                    <Folder size={18} className="text-primary"/>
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
                            title="Open Workspace"
                            className="hover:bg-success/10 hover:text-success"
                            onClick={handleOpenClick}>
                        <ExternalLink/>
                    </Button>
                    <Button size="icon"
                            variant="ghost"
                            title="Edit Workspace"
                            className="hover:bg-warning/10 hover:text-warning"
                            onClick={handleEditClick}>
                        <Pencil/>
                    </Button>
                    <Button size="icon"
                            variant="ghost"
                            title="Delete Workspace"
                            className="hover:bg-destructive/10 hover:text-destructive"
                            onClick={handleDeleteClick}>
                        <Trash2/>
                    </Button>
                </div>
            </TableCell>
        </TableRow>
    );
});