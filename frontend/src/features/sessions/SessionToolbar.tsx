import FilterToolbar from "@/components/common/toolbar/FilterToolbar.tsx";
import {Button} from "@/components/ui/button.tsx";
import {Plus} from "lucide-react";

type SessionToolbarProps = {
    onCreateSession: () => void;
    filterValue: string;
    countSessions: number;
    onFilterChange: (value: string) => void;
    refreshing?: boolean;
};

export default function SessionToolbar({
                                           onCreateSession,
                                           filterValue,
                                           countSessions,
                                           onFilterChange,
                                           refreshing
                                       }: SessionToolbarProps) {
    return (
        <FilterToolbar
            filterValue={filterValue}
            onFilterChange={onFilterChange}
            filterLabel="Filter sessions"
            placeholder="Filter sessions..."
            countItems={countSessions}
            refreshing={refreshing}
            action={
                <Button onClick={onCreateSession}>
                    <Plus data-icon="inline-start"/> New Session
                </Button>
            }
        />
    );
}
