import {CheckCircle2, CircleAlert, type LucideIcon, TriangleAlert} from "lucide-react";
import type {ParserInfo} from "@/lib/api/types.ts";

type Tone = keyof typeof toneClassName;

type BannerConfig = {
    tone: Tone;
    icon: LucideIcon;
    title: string;
    detail: string;
};

const toneClassName = {
    success: 'bg-success/10 text-success',
    warning: 'bg-warning/10 text-warning',
    error: 'bg-destructive/10 text-destructive',
} as const;

type ParserHealthKey = `${boolean}|${boolean}`;

const bannerConfig: Record<ParserHealthKey, BannerConfig> = {
    'true|false': {
        tone: 'success', icon: CheckCircle2,
        title: 'Parsing completed without reported errors',
        detail: "The log's completion marker was found and the parser reported no parse errors. This describes " +
            "the parse only — application classes may still be unresolved when no class locations were configured.",
    },
    'true|true': {
        tone: 'error', icon: CircleAlert,
        title: 'Parsing completed with errors',
        detail: "The log's completion marker was found, but the parser reported parse errors — see Diagnostics below.",
    },
    'false|false': {
        tone: 'warning', icon: TriangleAlert,
        title: 'Parsing incomplete; no errors reported',
        detail: "No completion marker was found in the log (it may be truncated), but the log parsed cleanly up to its end.",
    },
    'false|true': {
        tone: 'error', icon: CircleAlert,
        title: 'Parsing incomplete with errors',
        detail: "No completion marker was found in the log (it may be truncated) and the parser reported parse errors — see Diagnostics below.",
    },
};

export function ParserHealth({info, hasErrors}: { info: ParserInfo; hasErrors: boolean }) {
    const key: ParserHealthKey = `${info.parseCompleted}|${hasErrors}`;
    const {tone, icon: Icon, title, detail} = bannerConfig[key];

    return (
        <div className={`flex items-start gap-2.5 rounded-lg p-3 ${toneClassName[tone]}`}>
            <Icon size={18} className="mt-0.5 shrink-0"/>
            <div>
                <p className="text-sm font-semibold">{title}</p>
                <p className="mt-0.5 text-xs leading-relaxed">{detail}</p>
            </div>
        </div>
    );
}
