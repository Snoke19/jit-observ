import type {ReactNode} from 'react';
import {cn} from 'cn';

type PanelProps = {
    title: string;
    headingId: string;
    description?: ReactNode;
    className?: string;
    children: ReactNode;
};

export function Panel({title, headingId, description, className, children}: PanelProps) {
    return (
        <section aria-labelledby={headingId}
                 className={cn('rounded-lg border bg-card p-3 text-card-foreground shadow-sm sm:p-4', className)}>
            <div className="mb-3">
                <h2 id={headingId} className="font-heading text-base font-semibold text-foreground">
                    {title}
                </h2>
                {description && (
                    <p className="mt-1 text-xs leading-relaxed text-muted-foreground">
                        {description}
                    </p>
                )}
            </div>
            {children}
        </section>
    );
}
