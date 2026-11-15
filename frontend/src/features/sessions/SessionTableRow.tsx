import type {SessionState, SessionStatus, SessionSummary} from "@/lib/api/types.ts";
import {TableCell, TableRow} from "@/components/ui/table";
import {AlertCircle, ChartNoAxesCombined, ExternalLink, Trash2, TriangleAlert} from "lucide-react";
import {Button} from "@/components/ui/button";
import type {MouseEvent} from 'react';
import {Badge} from "@/components/ui/badge.tsx";

type SessionTableRowProps = {
    session: SessionSummary;
    disabled?: boolean;
    onOpen: (session: SessionSummary) => void;
    onDelete: (session: SessionSummary) => void;
};

export default function SessionTableRow({session, disabled = false, onOpen, onDelete}: SessionTableRowProps) {
    const sessionName = session.name ?? session.id;

    const handleOpenSession = () => onOpen(session);
    const handleOpenClick = (event: MouseEvent<HTMLButtonElement>) => {
        event.stopPropagation();
        onOpen(session);
    };
    const handleDeleteClick = (event: MouseEvent<HTMLButtonElement>) => {
        event.stopPropagation();
        onDelete(session);
    };

    return (
        <TableRow onClick={handleOpenSession} className="cursor-pointer transition-colors">
            <TableCell className="font-mono text-xs font-semibold text-foreground">
                <div className="flex min-w-0 items-center gap-1">
                    <ChartNoAxesCombined size={18} className="shrink-0 text-primary"/>
                    <span className="break-all">{sessionName}</span>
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
                            aria-label={`Open session ${sessionName}`}
                            title="Open Session"
                            className="hover:bg-success/10 hover:text-success"
                            onClick={handleOpenClick}
                            disabled={disabled}>
                        <ExternalLink/>
                    </Button>
                    <Button variant="ghost"
                            size="icon"
                            aria-label={`Delete session ${sessionName}`}
                            title="Delete Session"
                            className="hover:bg-destructive/10 hover:text-destructive"
                            onClick={handleDeleteClick}
                            disabled={disabled}>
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
