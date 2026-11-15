import type {ReactNode} from 'react';
import {CircleAlert} from 'lucide-react';
import {Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle,} from '@/components/ui/empty.tsx';

type ErrorViewProps = {
    title: string;
    description: string;
    actions?: ReactNode;
};

export default function ErrorView({title, description, actions}: ErrorViewProps) {
    return (
        <Empty role="alert">
            <EmptyHeader>
                <EmptyMedia variant="icon" className="bg-destructive/10 text-destructive">
                    <CircleAlert aria-hidden="true"/>
                </EmptyMedia>
                <EmptyTitle>{title}</EmptyTitle>
                <EmptyDescription>{description}</EmptyDescription>
            </EmptyHeader>
            {actions && (
                <EmptyContent>
                    <div className="flex flex-wrap items-center justify-center gap-2">{actions}</div>
                </EmptyContent>
            )}
        </Empty>
    );
}
