import {Loader2Icon} from 'lucide-react';

export default function RouteLoading({label}: { label: string }) {
    return (
        <div role="status" className="flex min-h-0 flex-1 items-center justify-center p-4">
            <div className="flex items-center justify-center gap-1.5 text-sm text-muted-foreground">
                <Loader2Icon aria-hidden="true" className="size-4.5 animate-spin text-primary"/>
                <span>{label}</span>
            </div>
        </div>
    );
}
