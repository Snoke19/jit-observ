import type {ParserInfo} from '@/lib/api';

import {Binary, Boxes, CheckCircle2, Cpu, FileText, type LucideIcon, TriangleAlert, Zap,} from 'lucide-react';

import {InfoList} from '../components/MetadataGrid.tsx';
import {Separator} from "@/components/ui/separator.tsx";
import {ParserHealth} from "@/features/workbench/views/ParserHealth.tsx";
import {ConfiguredLocationList} from "@/features/workbench/views/ConfiguredLocationList.tsx";
import {ClassLocationsExplorer} from "@/features/workbench/views/ClassLocationsExplorer.tsx";
import {LineDistribution} from "@/features/workbench/views/LineDistribution.tsx";
import type {ReactNode} from "react";
import {formatLocalTimestamp} from '@/lib/format.ts';

const numberFormatter = new Intl.NumberFormat('en-US');

type StatItemProps = {
    icon?: LucideIcon;
    label: string;
    value: string;
    detail?: string;
}

type ReportSectionProps = {
    title: string;
    description: string;
    children: ReactNode;
}

export function ParserReport({info}: { info: ParserInfo }) {
    const totalClassifiedLines = info.totalClassifiedLines;
    const errorCount = info.parseErrors.length;
    const configWarningCount = info.configurationWarnings.length;
    const parserWarningCount = info.parserWarnings.length;
    const hasErrors = info.hasParseError || errorCount > 0;
    const hasHiddenClassWarning = info.hiddenClassWarningNeeded || Boolean(info.hiddenClassWarning);
    const hasDiagnostics =
        hasErrors || configWarningCount > 0 || parserWarningCount > 0 || hasHiddenClassWarning
        || info.parserMessages.length > 0;
    const applicationPackage = info.mainClass && info.mainClass.lastIndexOf('.') >= 0
        ? info.mainClass.slice(0, info.mainClass.lastIndexOf('.'))
        : null;

    return (
        <div className="flex flex-col gap-3">
            <Separator/>
            <ReportSection title="At a glance"
                           description="Parser health and the shape of the classified log before the detailed lists.">
                <ParserHealth info={info} hasErrors={hasErrors}/>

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

            <Separator/>
            <ReportSection title="Diagnostics"
                           description="Configuration limitations, parser warnings and parse errors are kept separate so their origins stay distinguishable.">
                <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">
                    <StatItem label="Parse errors" value={formatNumber(errorCount)}/>
                    <StatItem label="Configuration warnings" value={formatNumber(configWarningCount)}/>
                    <StatItem label="Parser warnings" value={formatNumber(parserWarningCount)}/>
                    <StatItem label="Parser messages" value={formatNumber(info.parserMessages.length)}/>
                </div>

                {hasHiddenClassWarning && (
                    <p className="flex items-start gap-2 rounded-lg bg-warning/10 px-3 py-2 text-xs leading-relaxed text-warning">
                        <TriangleAlert size={16} className="mt-0.5 shrink-0"/>
                        <span>
                            Warning: {info.hiddenClassWarning || 'A hidden-class warning was reported for this log.'}
                        </span>
                    </p>
                )}

                {hasDiagnostics ? (
                    <div className="flex flex-col gap-4">
                        {errorCount > 0 && (
                            <InfoList label="Parse errors" items={info.parseErrors} tone="error"/>
                        )}
                        {configWarningCount > 0 && (
                            <InfoList label="Configuration warnings" items={info.configurationWarnings} tone="warning"/>
                        )}
                        {parserWarningCount > 0 && (
                            <InfoList label="Parser warnings" items={info.parserWarnings} tone="warning"/>
                        )}
                        {info.parserMessages.length > 0 && (
                            <ParserMessagesList items={info.parserMessages}/>
                        )}
                    </div>
                ) : (
                    <p className="flex items-center gap-2 rounded-lg bg-success/10 px-3 py-2 text-xs text-success">
                        <CheckCircle2 size={16} className="shrink-0"/>
                        No diagnostics were reported. A clean parse does not imply the analysis is
                        complete — check the configuration and location sections below.
                    </p>
                )}
            </ReportSection>

            <Separator/>
            <ReportSection title="Log source and JVM"
                           description="Where the report came from and the runtime context detected by the parser.">
                <div className="grid items-start gap-3 lg:grid-cols-2">
                    <FactGroup icon={FileText} title="Log source">
                        <FactRow label="Log file" value={info.logFile ?? '—'}/>
                        <FactRow label="Log format" value={info.logFormat}/>
                        <FactRow label="Base timestamp" value={formatBaseTimestamp(info.baseTimestamp)}/>
                        <FactRow label="Log completed"
                                 value={info.parseCompleted ? 'Complete' : 'Completion marker absent'}/>
                    </FactGroup>

                    <FactGroup icon={Cpu} title="Runtime">
                        <FactRow label="JDK major version"
                                 value={info.jdkMajorVersion > 0 ? String(info.jdkMajorVersion) : '—'}/>
                        <FactRow label="JVM version" value={info.vmVersion ?? '—'}/>
                        <FactRow label="Main class" value={info.mainClass ?? '—'}/>
                        <FactRow label="Parser" value={`${info.parserName} ${info.parserVersion}`}/>
                    </FactGroup>
                </div>
            </ReportSection>

            <Separator/>
            <ReportSection
                title="Classes and locations"
                description="Logged locations are derived from the log and may refer to paths on the machine that
                produced it. Configured class/source locations are server-side paths used for analysis; empty
                source locations only mean source lookup was not configured. Model classes are class names, not
                filesystem locations."
            >
                <div className="grid items-start gap-4 xl:grid-cols-2">
                    <div className="flex min-w-0 flex-col gap-2">
                        <ClassLocationsExplorer title="Model classes"
                                                locations={info.modelClasses}
                                                applicationPackage={applicationPackage}/>
                        {info.modelClasses.length === 0 && (
                            <EmptyListNote>
                                No classes were registered in the parser model.
                            </EmptyListNote>
                        )}
                    </div>
                    <div className="flex min-w-0 flex-col gap-2">
                        <ClassLocationsExplorer title="Logged class locations"
                                                locations={info.loggedClassLocations}
                                                applicationPackage={applicationPackage}/>
                        {info.loggedClassLocations.length === 0 && (
                            <EmptyListNote>
                                No class locations were parsed from the log.
                            </EmptyListNote>
                        )}
                    </div>
                </div>
                <div className="grid items-start gap-4 xl:grid-cols-2">
                    <ConfiguredLocationList
                        label="Configured class locations"
                        locations={info.configuredClassLocations}
                        emptyNote="No class locations were configured for this parse — application classes may not have been resolved."
                    />
                    <ConfiguredLocationList
                        label="Configured source locations"
                        locations={info.configuredSourceLocations}
                        emptyNote="No source locations were configured — source viewing is simply unavailable, which is not a parse failure."
                    />
                </div>
            </ReportSection>
        </div>
    );
}

function ReportSection({title, description, children}: ReportSectionProps) {
    return (
        <section className="flex flex-col gap-3">
            <div>
                <h3 className="font-mono text-xs font-semibold tracking-wider text-foreground uppercase">{title}</h3>
                <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">{description}</p>
            </div>
            {children}
        </section>
    );
}

function StatItem({icon: Icon, label, value, detail}: StatItemProps) {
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

function EmptyListNote({children}: { children: ReactNode }) {
    return (
        <p className="rounded-lg bg-muted/40 p-3 text-xs leading-relaxed text-muted-foreground">
            {children}
        </p>
    );
}

function FactGroup({icon: Icon, title, children}: { icon: LucideIcon; title: string; children: ReactNode; }) {
    return (
        <div className="flex flex-col rounded-lg bg-muted/35 p-3">
            <p className="flex items-center gap-1.5 font-mono text-xs font-semibold tracking-wider text-foreground uppercase">
                <Icon size={14} className="shrink-0 text-primary"/>
                {title}
            </p>
            <div className="mt-1.5 flex flex-col">
                {children}
            </div>
        </div>
    );
}

function FactRow({label, value}: { label: string; value: string }) {
    return (
        <div className="flex items-baseline justify-between gap-3 border-b border-border/40 py-1.5 last:border-b-0">
            <span className="shrink-0 font-mono text-[11px] tracking-wider text-muted-foreground uppercase">
                {label}
            </span>
            <span className="min-w-0 text-end font-mono text-xs leading-relaxed break-all text-foreground">
                {value}
            </span>
        </div>
    );
}

function ParserMessagesList({items}: { items: string[] }) {
    return (
        <details className="rounded-lg bg-muted/40 px-3 py-2">
            <summary
                className="cursor-pointer select-none font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                Parser messages ({formatNumber(items.length)})
            </summary>
            <ul className="mt-2 flex max-h-80 flex-col gap-0.5 overflow-auto rounded-lg bg-background/60 p-1.5 font-mono text-xs text-muted-foreground">
                {items.map((item, index) => (
                    <li key={`${index}-${item}`}
                        className="rounded-md px-2 py-1 leading-relaxed break-all hover:bg-accent/60 hover:text-accent-foreground">
                        {item}
                    </li>
                ))}
            </ul>
        </details>
    );
}

function formatNumber(value: number): string {
    return numberFormatter.format(value);
}

function formatPercent(value: number, total: number): string {
    if (total <= 0) {
        return '0.00%';
    }

    const percent = (value / total) * 100;
    return `${percent.toFixed(2)}%`;
}

function formatBaseTimestamp(value: number): string {
    if (value > 0) {
        const date = new Date(value);
        if (!Number.isNaN(date.getTime())) {
            return formatLocalTimestamp(date.toISOString());
        }
    }
    return '-';
}
