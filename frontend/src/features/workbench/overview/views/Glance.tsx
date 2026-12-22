import {ReportSection} from "@/features/workbench/overview/components/ReportSection.tsx";
import type {ParserInfo} from "@/lib/api/types.ts";
import {Binary, Boxes, CheckCircle2, CircleAlert, FileText, type LucideIcon, TriangleAlert, Zap} from 'lucide-react';
import {formatNumber, formatPercent} from "@/lib/format.ts";
import {cn} from "cn";
import {StatItem} from "@/features/workbench/overview/components/StatItem.tsx";
import type {ParserInfoErrorItemsProps} from "@/features/workbench/overview/components/types.ts";

export function Glance({info, parseErrorItems}: ParserInfoErrorItemsProps) {
    const totalClassifiedLines = info.totalClassifiedLines;

    return (
        <ReportSection title="At a glance"
                       description="Parser health and the shape of the classified log before the detailed lists.">
            <ParseHealthBanner info={info} hasErrors={parseErrorItems.length > 0}/>
            <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">
                <StatItem
                    icon={FileText}
                    label="Classified lines"
                    value={formatNumber(totalClassifiedLines)}
                    detail="Header, class loading, compilation, and assembly"
                />
                <StatItem
                    icon={Zap}
                    label="Compilation lines"
                    value={formatNumber(info.compilationLines)}
                    detail={`${formatPercent(info.compilationLines, totalClassifiedLines)} of classified lines`}
                />
                <StatItem
                    icon={Binary}
                    label="Assembly lines"
                    value={formatNumber(info.assemblyLines)}
                    detail={`${formatPercent(info.assemblyLines, totalClassifiedLines)} of classified lines`}
                />
                <StatItem
                    icon={Boxes}
                    label="Model classes"
                    value={formatNumber(info.modelClasses.length)}
                    detail={`${formatNumber(info.loggedClassLocations.length)} logged class locations`}
                />
            </div>
            <LineDistribution info={info} total={totalClassifiedLines}/>
        </ReportSection>
    )
}

function LineDistribution({info, total}: { info: ParserInfo; total: number }) {
    const categories = [
        {label: 'Header', value: info.headerLines, className: 'bg-chart-1'},
        {label: 'Class loader', value: info.classLoaderLines, className: 'bg-chart-2'},
        {label: 'Compilation', value: info.compilationLines, className: 'bg-chart-3'},
        {label: 'Assembly', value: info.assemblyLines, className: 'bg-chart-4'},
    ];

    return (
        <section className="rounded-lg bg-card">
            <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                Classified line distribution
            </h4>
            <div role="img" className="mt-3 flex h-3 overflow-hidden rounded-full bg-muted">
                {categories.map((category) => {
                    const percentage = total > 0 ? Math.max(0, Math.min((category.value / total) * 100, 100)) : 0;

                    return (
                        <span
                            key={category.label}
                            className={`${category.className} transition-[width]`}
                            style={{width: `${percentage}%`}}
                        />
                    );
                })}
            </div>
            <ul className="mt-3 flex flex-wrap gap-2">
                {categories.map((category) => (
                    <li key={category.label}
                        className="flex min-w-36 flex-1 items-center justify-between gap-3 rounded-md bg-muted/40 px-2.5 py-2">
                        <span className="flex min-w-0 items-center gap-2 text-xs text-muted-foreground">
                            <span className={cn('size-2.5 shrink-0 rounded-full', category.className)}/>
                            <span className="truncate">{category.label}</span>
                        </span>

                        <span className="shrink-0 text-right font-mono text-xs tabular-nums">
                            <span className="font-medium text-foreground">
                                {formatNumber(category.value)}
                            </span>
                            <span className="ml-1.5 text-muted-foreground">
                                {total > 0 ? formatPercent(category.value, total) : '0%'}
                            </span>
                        </span>
                    </li>
                ))}
            </ul>
        </section>
    );
}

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

function ParseHealthBanner({info, hasErrors}: { info: ParserInfo; hasErrors: boolean }) {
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