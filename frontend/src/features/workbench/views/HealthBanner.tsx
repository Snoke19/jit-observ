import type {LucideIcon} from "lucide-react";

type HealthBannerProps = {
    tone: keyof typeof healthBannerToneClassName;
    icon: LucideIcon;
    title: string;
    detail: string;
}

export function HealthBanner({tone, icon: Icon, title, detail}: HealthBannerProps) {
    return (
        <div className={`flex items-start gap-2.5 rounded-lg p-3 ${healthBannerToneClassName[tone]}`}>
            <Icon aria-hidden="true" size={18} className="mt-0.5 shrink-0"/>
            <div>
                <p className="text-sm font-semibold">{title}</p>
                <p className="mt-0.5 text-xs leading-relaxed">{detail}</p>
            </div>
        </div>
    );
}

const healthBannerToneClassName = {
    success: 'bg-success/10 text-success',
    warning: 'bg-warning/10 text-warning',
    error: 'bg-destructive/10 text-destructive',
} as const;