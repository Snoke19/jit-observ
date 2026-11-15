import type {LoaderFunctionArgs} from 'react-router';
import type {WorkspaceSummary} from "@/lib/api/types.ts";
import {listWorkspaces} from "@/lib/api/workspaces.ts";

export async function workspacesLoader({request}: LoaderFunctionArgs): Promise<WorkspaceSummary[]> {
    return listWorkspaces(request.signal);
}
