import {Badge} from '@/components/ui/badge.tsx';
import {cn} from 'cn';

export type BadgeData = {
    className: string;
    label: string;
    title: string;
};

type ClassificationBadgeProps = {
    badge: BadgeData | null;
    fallback?: string;
    className?: string;
    titlePrefix?: string;
};

/**
 * Renders a classification badge (compiler, kind, level) from the
 * `{label, title, className}` shape returned by the color utility functions.
 * Shows a text fallback when the badge is null.
 */
export function ClassificationBadge({badge, fallback = 'N/A', className, titlePrefix}: ClassificationBadgeProps) {
    if (badge === null) {
        return <>{fallback}</>;
    }
    return (
        <Badge
            variant="ghost"
            title={titlePrefix ? `${titlePrefix}${badge.title}` : badge.title}
            className={cn(className, badge.className)}
        >
            {badge.label}
        </Badge>
    );
}
