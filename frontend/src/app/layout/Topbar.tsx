import {Terminal} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';

export default function Topbar() {
    return (
        <header
            className="z-50 flex h-12 shrink-0 items-center justify-between border-b bg-card px-4 text-card-foreground shadow-sm"
        >
            <div className="flex min-w-0 items-center gap-2.5">
                <span
                    className="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary text-primary-foreground">
                    <Terminal aria-hidden="true" size={16}/>
                </span>
                <span className="truncate text-sm font-semibold tracking-tight">
                    JIT Observatory
                </span>
                <Badge variant="secondary">
                    v0.0.1-alpha
                </Badge>
            </div>
        </header>
    );
}
