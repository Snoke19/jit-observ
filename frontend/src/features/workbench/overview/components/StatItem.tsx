import type {LucideIcon} from "lucide-react";

type StatItemProps = {
    icon?: LucideIcon;
    label: string;
    value: string;
    detail?: string;
};

export function StatItem({icon: Icon, label, value, detail}: StatItemProps) {
    return (
        <div className="rounded-lg bg-muted/40 p-2.5">
            <div className="flex items-center gap-1.5 font-mono text-xs tracking-wider text-muted-foreground uppercase">
                {Icon && <Icon size={14} className="shrink-0"/>}
                <span>{label}</span>
            </div>
            <p className="mt-1 text-lg font-semibold text-foreground tabular-nums">{value}</p>
            {detail && <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">{detail}</p>}
        </div>
    );
}