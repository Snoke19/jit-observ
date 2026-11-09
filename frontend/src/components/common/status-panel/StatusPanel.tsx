import type {ReactNode} from 'react';
import {cn} from 'cn';

type StatusPanelProps = {
    role?: 'status' | 'alert';
    children: ReactNode;
    action?: ReactNode;
    className?: string;
};

export function StatusPanel({role, children, action, className,}: StatusPanelProps) {
    return (
        <div role={role}
             className={cn(
                 'flex flex-col items-center gap-2 rounded-xl border bg-card p-6 text-center text-sm text-muted-foreground shadow-sm',
                 className,
             )}
        >
            <p>{children}</p>
            {action}
        </div>
    );
}
