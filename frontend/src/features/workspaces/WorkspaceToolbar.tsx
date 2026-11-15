import FilterToolbar from "@/components/common/toolbar/FilterToolbar.tsx";
import {Button} from "@/components/ui/button.tsx";
import {Plus} from "lucide-react";

type WorkspaceToolbarProps = {
    onCreateWorkspace: () => void;
    filterValue: string;
    countWorkspaces: number;
    onFilterChange: (value: string) => void;
    refreshing?: boolean;
};

export default function WorkspaceToolbar({
                                             onCreateWorkspace,
                                             filterValue,
                                             countWorkspaces,
                                             onFilterChange,
                                             refreshing
                                         }: WorkspaceToolbarProps) {
    return (
        <FilterToolbar
            filterValue={filterValue}
            onFilterChange={onFilterChange}
            filterLabel="Filter workspaces"
            placeholder="Filter workspaces..."
            countItems={countWorkspaces}
            refreshing={refreshing}
            action={
                <Button onClick={onCreateWorkspace}>
                    <Plus data-icon="inline-start"/> Create Workspace
                </Button>
            }
        />
    );
}
