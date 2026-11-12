import type {ParserInfo} from "@/lib/api";
import {CheckCircle2, CircleAlert, type LucideIcon, TriangleAlert} from "lucide-react";

type ParserHealthProp = {
    info: ParserInfo;
    hasErrors: boolean;
}

type HealthBannerProps = {
    tone: keyof typeof healthBannerToneClassName;
    icon: LucideIcon;
    title: string;
    detail: string;
}

export function ParserHealth({info, hasErrors}: ParserHealthProp) {
    if (info.parseCompleted && !hasErrors) {
        return (
            <HealthBanner
                tone="success" icon={CheckCircle2}
                title="Parsing completed without reported errors"
                detail="The log's completion marker was found and the parser reported no parse errors. This describes
                the parse only — application classes may still be unresolved when no class locations were configured."/>
        );
    }

    if (info.parseCompleted && hasErrors) {
        return (
            <HealthBanner
                tone="error" icon={CircleAlert}
                title="Parsing completed with errors"
                detail="The log's completion marker was found, but the parser reported parse errors — see Diagnostics below."/>
        );
    }

    if (!info.parseCompleted && !hasErrors) {
        return (
            <HealthBanner
                tone="warning" icon={TriangleAlert}
                title="Parsing incomplete; no errors reported"
                detail="No completion marker was found in the log (it may be truncated), but the log parsed cleanly up to its end."/>
        );
    }

    return (
        <HealthBanner
            tone="error" icon={CircleAlert}
            title="Parsing incomplete with errors"
            detail="No completion marker was found in the log (it may be truncated) and the parser reported parse errors — see Diagnostics below."/>
    );
}

function HealthBanner({tone, icon: Icon, title, detail}: HealthBannerProps) {
    return (
        <div className={`flex items-start gap-2.5 rounded-lg p-3 ${healthBannerToneClassName[tone]}`}>
            <Icon size={18} className="mt-0.5 shrink-0"/>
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