import type {ReactNode} from "react";

type ReportSectionProps = {
    title?: string;
    children: ReactNode;
}

export function ReportSection({title, children}: ReportSectionProps) {
    return (
        <section className="flex flex-col gap-3">
            <div>
                {title && (
                    <h3 className="font-mono text-xs font-semibold tracking-wider text-foreground uppercase">
                        {title}
                    </h3>
                )}
            </div>
            {children}
        </section>
    );
}