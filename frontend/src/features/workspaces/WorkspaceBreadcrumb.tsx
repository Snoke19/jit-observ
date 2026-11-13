import {Link} from 'react-router';
import {
    Breadcrumb,
    BreadcrumbItem,
    BreadcrumbLink,
    BreadcrumbList,
    BreadcrumbPage,
    BreadcrumbSeparator,
} from '@/components/ui/breadcrumb';
import type {WorkspaceSummary} from '@/lib/api';
import {sessionPath} from '@/features/sessions/sessionPath.ts';

type WorkspaceBreadcrumbProps = {
    workspace: Pick<WorkspaceSummary, 'id' | 'name'>;
    sessionName: string | null;
};

const content = 'flex items-center gap-1';
const labelClassName = 'font-medium text-xs';
const separatorClassName = 'text-muted-foreground';

const linkClassName = `${content} text-muted-foreground transition-colors hover:text-foreground text-xs`;
const pageClassName = `${content} text-foreground`;

export function WorkspaceBreadcrumb({
                                        workspace,
                                        sessionName,
                                    }: WorkspaceBreadcrumbProps) {
    const workspaceLabel = `${workspace.name} (ID: ${workspace.id})`;
    const workspacePath = sessionPath(workspace.id);

    return (
        <Breadcrumb>
            <BreadcrumbList className="gap-1">
                <BreadcrumbItem>
                    <BreadcrumbLink className={linkClassName} render={<Link to="/workspaces">WORKSPACES</Link>}/>
                </BreadcrumbItem>
                <BreadcrumbSeparator className={separatorClassName}>/</BreadcrumbSeparator>
                <BreadcrumbItem>
                    {renderWorkspaceBreadcrumb(workspaceLabel, workspacePath, !!sessionName)}
                </BreadcrumbItem>
                {renderSessionBreadcrumb(sessionName)}
            </BreadcrumbList>
        </Breadcrumb>
    );
}

function renderWorkspaceBreadcrumb(workspaceLabel: string, workspacePath: string, hasSession: boolean) {
    return hasSession ? (
        <BreadcrumbLink className={linkClassName} render={<Link to={workspacePath}>{workspaceLabel}</Link>}/>
    ) : (
        <BreadcrumbPage className={`${pageClassName} ${labelClassName}`}>
            {workspaceLabel}
        </BreadcrumbPage>
    );
}

function renderSessionBreadcrumb(sessionName: string | null) {
    if (!sessionName) return null;

    return (
        <>
            <BreadcrumbSeparator className={separatorClassName}>/</BreadcrumbSeparator>
            <BreadcrumbItem>
                <BreadcrumbPage className={pageClassName}>
                    <span className={labelClassName}>{sessionName}</span>
                </BreadcrumbPage>
            </BreadcrumbItem>
        </>
    );
}