import type {ReactNode} from 'react';
import {cn} from 'cn';

type TableCardProps = {
    children: ReactNode;
    className?: string;
};

/**
 * Single tonal surface for a data-list block: the toolbar, any list status,
 * and the table share this shell. It separates from the page canvas through
 * the card/background tone step rather than a border or shadow.
 */
export function TableCard({children, className}: TableCardProps) {
    return (
        <div
            className={cn(
                'overflow-hidden rounded-xl bg-card text-card-foreground',
                className,
            )}
        >
            {children}
        </div>
    );
}
