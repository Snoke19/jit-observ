import type {ReactNode} from "react";

type ReportSectionProps = {
    title: string;
    description: string;
    children: ReactNode;
}

export function ReportSection({title, description, children}: ReportSectionProps) {
    return (
        <section className="flex flex-col gap-3">
            <div>
                <h3 className="font-mono text-xs font-semibold tracking-wider text-foreground uppercase">
                    {title}
                </h3>
                <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">
                    {description}
                </p>
            </div>
            {children}
        </section>
    );
}