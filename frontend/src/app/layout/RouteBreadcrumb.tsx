import {Fragment} from 'react';
import {generatePath, Link, useLocation, useMatches} from 'react-router';
import {
    Breadcrumb,
    BreadcrumbItem,
    BreadcrumbLink,
    BreadcrumbList,
    BreadcrumbPage,
    BreadcrumbSeparator,
} from '@/components/ui/breadcrumb.tsx';

export type BreadcrumbHandle<TData = unknown> = {
    breadcrumb: {
        label: string | ((data: TData | undefined) => string | null);
        to?: string;
        preserveSearch?: boolean;
    };
};

const breadcrumbClassName = 'border-b bg-muted/50 px-4 py-2 font-mono text-xs';
const content = 'flex items-center gap-1';
const labelClassName = 'font-medium text-xs';
const separatorClassName = 'text-muted-foreground';
const linkClassName = `${content} text-muted-foreground transition-colors hover:text-foreground text-xs`;
const pageClassName = `${content} text-foreground`;

type Crumb = {
    id: string;
    label: string;
    to?: string;
};

export function RouteBreadcrumb() {
    const matches = useMatches();
    const location = useLocation();
    const crumbs: Crumb[] = [];

    for (const match of matches) {
        if (!isBreadcrumbHandle(match.handle)) continue;

        const {label: labelSource, to, preserveSearch} = match.handle.breadcrumb;
        const label = typeof labelSource === 'function' ? labelSource(match.data) : labelSource;
        if (!label) continue;

        const path = to ? generatePath(to, match.params) : undefined;
        crumbs.push({
            id: match.id,
            label,
            to: path ? `${path}${preserveSearch ? location.search : ''}` : undefined,
        });
    }

    if (crumbs.length === 0) return null;

    return (
        <Breadcrumb className={breadcrumbClassName}>
            <BreadcrumbList className="gap-1">
                {crumbs.map((crumb, index) => {
                    const isCurrent = index === crumbs.length - 1;
                    return (
                        <Fragment key={crumb.id}>
                            {index > 0 && (
                                <BreadcrumbSeparator
                                    className={separatorClassName}>/</BreadcrumbSeparator>
                            )}
                            <BreadcrumbItem>
                                {isCurrent ? (
                                    <BreadcrumbPage className={`${pageClassName} ${labelClassName}`}>
                                        {crumb.label}
                                    </BreadcrumbPage>
                                ) : crumb.to ? (
                                    <BreadcrumbLink
                                        className={linkClassName}
                                        render={<Link to={crumb.to}>{crumb.label}</Link>}
                                    />
                                ) : (
                                    <span className={labelClassName}>{crumb.label}</span>
                                )}
                            </BreadcrumbItem>
                        </Fragment>
                    );
                })}
            </BreadcrumbList>
        </Breadcrumb>
    );
}

function isBreadcrumbHandle(handle: unknown): handle is BreadcrumbHandle {
    if (typeof handle !== 'object' || handle === null || !('breadcrumb' in handle)) {
        return false;
    }

    const {breadcrumb} = handle;
    if (typeof breadcrumb !== 'object' || breadcrumb === null || !('label' in breadcrumb)) {
        return false;
    }

    const {label} = breadcrumb;
    if (typeof label !== 'string' && typeof label !== 'function') {
        return false;
    }

    return (!('to' in breadcrumb) || typeof breadcrumb.to === 'string')
        && (!('preserveSearch' in breadcrumb) || typeof breadcrumb.preserveSearch === 'boolean');
}
