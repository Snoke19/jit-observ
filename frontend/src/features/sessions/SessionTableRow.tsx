import type {MouseEvent} from 'react';
import {Link, useNavigate} from 'react-router';
import {AlertCircle, ChartNoAxesCombined, Trash2, TriangleAlert} from "lucide-react";
import {TableCell, TableRow} from "@/components/ui/table";
import {Button} from "@/components/ui/button";
import {Badge} from "@/components/ui/badge.tsx";
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import type {SessionState, SessionStatus, SessionSummary} from "@/lib/api/types.ts";

type SessionTableRowProps = {
    workspaceId: string;
    session: SessionSummary;
    onDelete: (session: SessionSummary) => void;
};

export default function SessionTableRow({workspaceId, session, onDelete}: SessionTableRowProps) {
    const navigate = useNavigate();
    const sessionName = session.name ?? session.id;

    const handleRowClick = (event: MouseEvent<HTMLTableRowElement>) => {
        if ((event.target as HTMLElement).closest('a, button')) {
            return;
        }
        if (window.getSelection()?.toString()) {
            return;
        }
        navigate(sessionPath(workspaceId, session.id));
    };

    return (
        <TableRow onClick={handleRowClick} className="cursor-pointer transition-colors">
            <TableCell className="font-mono text-xs font-semibold text-foreground">
                <div className="flex min-w-0 items-center gap-1">
                    <ChartNoAxesCombined size={18} className="shrink-0 text-primary"/>
                    <Link to={sessionPath(workspaceId, session.id)}
                          className="break-all underline-offset-2 hover:underline">
                        {sessionName}
                    </Link>
                </div>
            </TableCell>
            <TableCell>
                {renderStateBadge(session.state)}
            </TableCell>
            <TableCell className="text-center font-mono text-xs text-foreground">
                {renderStatusBadge(session.status)}
            </TableCell>
            <TableCell className="text-xs text-muted-foreground">
                <span className="break-all">{renderDiagnostics(session)}</span>
            </TableCell>
            <TableCell className="text-right">
                <div className="flex items-center justify-end gap-1">
                    <Button variant="ghost"
                            size="icon"
                            aria-label={`Delete session ${sessionName}`}
                            title="Delete Session"
                            className="hover:bg-destructive/10 hover:text-destructive"
                            onClick={() => onDelete(session)}>
                        <Trash2/>
                    </Button>
                </div>
            </TableCell>
        </TableRow>
    );
}

type BadgeVariant = 'secondary' | 'outline' | 'destructive';

const stateBadgeStyles: Record<SessionState, { variant: BadgeVariant; dotClassName: string; className?: string }> = {
    DONE: {
        variant: 'secondary',
        className: 'bg-success/10 text-success',
        dotClassName: 'bg-success',
    },
    RUNNING: {
        variant: 'secondary',
        dotClassName: 'animate-pulse bg-foreground',
    },
    PENDING: {
        variant: 'outline',
        dotClassName: 'bg-muted-foreground',
    },
    FAILED: {
        variant: 'destructive',
        dotClassName: 'bg-destructive',
    },
};

const statusBadgeVariants: Record<SessionStatus, BadgeVariant> = {
    OK: 'secondary',
    WARN: 'secondary',
    ERROR: 'destructive',
};

function renderStatusBadge(status: SessionStatus | null) {
    if (!status) {
        return null;
    }

    return (
        <Badge variant={statusBadgeVariants[status]}
               className={
                   status === 'WARN'
                       ? 'border-transparent bg-warning/10 text-warning'
                       : undefined
               }>
            {status}
        </Badge>
    );
}

function renderStateBadge(state: SessionState) {
    const {variant, className} = stateBadgeStyles[state];

    return (
        <Badge variant={variant} className={className}>
            <span className="size-1.5 shrink-0 rounded-full bg-current" aria-hidden="true"/>
            {state}
        </Badge>
    );
}

/**
 * The session summary carries no diagnostic text fields; diagnostics are
 * derived from the state/status pairing of the spec.
 */
function renderDiagnostics(session: SessionSummary) {
    if (session.state === 'FAILED') {
        return (
            <span className="flex items-center gap-1 truncate text-destructive">
        <AlertCircle size={14} className="shrink-0 text-destructive"/>
        <span className="truncate">Session processing failed.</span>
      </span>
        );
    }

    if (session.state === 'PENDING') {
        return (
            <span className="truncate text-muted-foreground">
        Awaiting HotSpot compilation log upload...
      </span>
        );
    }

    if (session.state === 'RUNNING') {
        return (
            <span className="truncate text-muted-foreground">
        Parsing compilation events ... method trees...
      </span>
        );
    }

    // state === 'DONE' — diagnostics follow the parse status.
    if (session.status === 'ERROR') {
        return (
            <span className="flex items-center gap-1 truncate text-destructive">
        <AlertCircle size={14} className="shrink-0 text-destructive"/>
        <span className="truncate">Parser reported recoverable errors; the report is still available.</span>
      </span>
        );
    }

    if (session.status === 'WARN') {
        return (
            <span className="flex items-center gap-1 truncate text-foreground">
        <TriangleAlert size={14} className="shrink-0"/>
        <span className="truncate">Parsed with warnings.</span>
      </span>
        );
    }

    return (
        <span className="truncate text-muted-foreground">
      Clean compilation log parse.
    </span>
    );
}
