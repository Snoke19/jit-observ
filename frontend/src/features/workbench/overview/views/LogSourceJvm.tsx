import {ReportSection} from "@/features/workbench/overview/components/ReportSection.tsx";
import {formatBaseTimestamp} from "@/lib/format.ts";
import {Cpu, FileText, type LucideIcon} from 'lucide-react';
import type {ReactNode} from "react";
import type {ParserInfoProps} from "@/features/workbench/overview/components/types.ts";

export function LogSourceJvm({info}: ParserInfoProps) {
    return (
        <ReportSection title="Log source and JVM"
                       description="Where the report came from and the runtime context detected by the parser.">
            <div className="grid items-start gap-3 lg:grid-cols-2">
                <FactGroup icon={FileText} title="Log source">
                    <FactRow label="Log file" value={info.logFile ?? '—'}/>
                    <FactRow label="Log format" value={info.logFormat ?? '—'}/>
                    <FactRow label="Base timestamp" value={formatBaseTimestamp(info.baseTimestamp)}/>
                    <FactRow label="Log completed"
                             value={info.parseCompleted ? 'Complete' : 'Completion marker absent'}/>
                </FactGroup>

                <FactGroup icon={Cpu} title="Runtime">
                    <FactRow label="JDK major version"
                             value={info.jdkMajorVersion > 0 ? String(info.jdkMajorVersion) : '—'}/>
                    <FactRow label="JVM version" value={info.vmVersion ?? '—'}/>
                    <FactRow label="Main class" value={info.mainClass ?? '—'}/>
                    <FactRow label="Parser"
                             value={[info.parserName, info.parserVersion].filter(Boolean).join(' ') || '—'}/>
                </FactGroup>
            </div>
        </ReportSection>
    )
}

type FactGroupProps = {
    icon: LucideIcon;
    title: string;
    children: ReactNode;
};

function FactGroup({icon: Icon, title, children}: FactGroupProps) {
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

type FactRowProps = {
    label: string;
    value: string;
};

function FactRow({label, value}: FactRowProps) {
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