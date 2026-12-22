type LoadingStateProps = {
    label: string;
    className?: string;
};

/**
 * Simple centered loading indicator for route-level loading states.
 */
export function LoadingState({label, className}: LoadingStateProps) {
    return (
        <div role="status" className={className ?? 'p-6 text-sm text-muted-foreground'}>
            {label}
        </div>
    );
}
