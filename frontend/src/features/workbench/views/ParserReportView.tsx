import {type ReactNode, useMemo, useState} from 'react';
import {
    Binary,
    Boxes,
    CheckCircle2,
    CircleAlert,
    Cpu,
    FileText,
    Hourglass,
    type LucideIcon,
    Search,
    TriangleAlert,
    Zap,
} from 'lucide-react';
import type {ParserInfo} from '@/lib/api';
import {Button} from '@/components/ui/button.tsx';
import {Input} from '@/components/ui/input.tsx';
import {cn} from 'cn';
import {formatLocalTimestamp} from '@/lib/format.ts';
import type {ParserState} from '../hooks/useSessionWorkbench.ts';
import {InfoList} from '../components/MetadataGrid.tsx';
import {ScrollArea} from '@/components/ui/scroll-area.tsx';
import {Separator} from "@/components/ui/separator.tsx";

const numberFormatter = new Intl.NumberFormat('en-US');

type ParserReportViewProps = {
    parser: ParserState;
};

/** The persisted JIT parser report, organized from summary to raw detail. */
export function ParserReportView({parser}: ParserReportViewProps) {
    if (parser.status === 'unavailable') {
        return (
            <div className="flex items-start gap-2 rounded-lg bg-muted/40 p-4 text-sm text-muted-foreground">
                <Hourglass aria-hidden="true" size={18} className="mt-0.5 shrink-0"/>
                <p>
                    Parser info becomes available after the compilation log is processed.
                </p>
            </div>
        );
    }

    return <ParserReport info={parser.info}/>;
}

function ParserReport({info}: { info: ParserInfo }) {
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
                    <p
                        className="flex items-start gap-2 rounded-lg bg-warning/10 px-3 py-2 text-xs leading-relaxed text-warning">
                        <TriangleAlert aria-hidden="true" size={16} className="mt-0.5 shrink-0"/>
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
                        <CheckCircle2 aria-hidden="true" size={16} className="shrink-0"/>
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
                        <LocatedClassesExplorer
                            classes={info.modelClasses}
                            applicationPackage={applicationPackage}
                        />
                        {info.modelClasses.length === 0 && (
                            <EmptyListNote>
                                No classes were registered in the parser model.
                            </EmptyListNote>
                        )}
                    </div>

                    <div className="flex min-w-0 flex-col gap-2">
                        <ClassLocationsExplorer
                            title="Logged class locations"
                            locations={info.loggedClassLocations}
                        />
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
                        emptyNote="No class locations were configured for this parse — application classes may
            not have been resolved."
                    />
                    <ConfiguredLocationList
                        label="Configured source locations"
                        locations={info.configuredSourceLocations}
                        emptyNote="No source locations were configured — source viewing is simply unavailable,
            which is not a parse failure."
                    />
                </div>
            </ReportSection>
        </div>
    );
}

function ReportSection({
                           title,
                           description,
                           children,
                       }: {
    title: string;
    description: string;
    children: ReactNode;
}) {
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

/**
 * Parser health from the two independent report flags: `parseCompleted`
 * (the log's end-of-complete-log marker was found) and `hasParseError`.
 * They are deliberately not conflated with each other, with the session
 * state/status, or with analysis completeness.
 */
function ParserHealth({info, hasErrors}: { info: ParserInfo; hasErrors: boolean }) {
    if (info.parseCompleted && !hasErrors) {
        return (
            <HealthBanner tone="success" icon={CheckCircle2}
                          title="Parsing completed without reported errors"
                          detail="The log's completion marker was found and the parser reported no parse
                    errors. This describes the parse only — application classes may still be
                    unresolved when no class locations were configured."/>
        );
    }

    if (info.parseCompleted && hasErrors) {
        return (
            <HealthBanner tone="error" icon={CircleAlert}
                          title="Parsing completed with errors"
                          detail="The log's completion marker was found, but the parser reported parse
                    errors — see Diagnostics below."/>
        );
    }

    if (!info.parseCompleted && !hasErrors) {
        return (
            <HealthBanner tone="warning" icon={TriangleAlert}
                          title="Parsing incomplete; no errors reported"
                          detail="No completion marker was found in the log (it may be truncated), but the
                    log parsed cleanly up to its end."/>
        );
    }

    return (
        <HealthBanner tone="error" icon={CircleAlert}
                      title="Parsing incomplete with errors"
                      detail="No completion marker was found in the log (it may be truncated) and the
                  parser reported parse errors — see Diagnostics below."/>
    );
}

const healthBannerToneClassName = {
    success: 'bg-success/10 text-success',
    warning: 'bg-warning/10 text-warning',
    error: 'bg-destructive/10 text-destructive',
} as const;

function HealthBanner({
                          tone,
                          icon: Icon,
                          title,
                          detail,
                      }: {
    tone: keyof typeof healthBannerToneClassName;
    icon: LucideIcon;
    title: string;
    detail: string;
}) {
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

function StatItem({
                      icon: Icon,
                      label,
                      value,
                      detail,
                  }: {
    icon?: LucideIcon;
    label: string;
    value: string;
    detail?: string;
}) {
    return (
        <div className="rounded-lg bg-muted/40 p-2.5">
            <div className="flex items-center gap-1.5 font-mono text-xs tracking-wider text-muted-foreground uppercase">
                {Icon && <Icon aria-hidden="true" size={14} className="shrink-0"/>}
                <span>{label}</span>
            </div>
            <p className="mt-1 text-lg font-semibold text-foreground tabular-nums">{value}</p>
            {detail && <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">{detail}</p>}
        </div>
    );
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
            <div className="flex flex-wrap items-center justify-between gap-2">
                <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                    Classified line distribution
                </h4>
            </div>

            <div
                role="img"
                aria-label={categories
                    .map((category) => `${category.label}: ${formatNumber(category.value)} lines`)
                    .join(', ')}
                className="mt-3 flex h-3 overflow-hidden rounded-full bg-muted"
            >
                {categories.map((category) => {
                    const percentage =
                        total > 0
                            ? Math.max(0, Math.min((category.value / total) * 100, 100))
                            : 0;

                    return (
                        <span
                            key={category.label}
                            aria-hidden="true"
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
              <span
                  aria-hidden="true"
                  className={cn('size-2.5 shrink-0 rounded-full', category.className)}
              />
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

function FactGroup({icon: Icon, title, children}: { icon: LucideIcon; title: string; children: ReactNode; }) {
    return (
        <div className="flex flex-col rounded-lg bg-muted/35 p-3">
            <p className="flex items-center gap-1.5 font-mono text-xs font-semibold tracking-wider text-foreground uppercase">
                <Icon aria-hidden="true" size={14} className="shrink-0 text-primary"/>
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

/**
 * Informational parser messages (severity INFO): collapsed by default so
 * progress chatter never dominates the overview, but one click away.
 */
function ParserMessagesList({items}: { items: string[] }) {
    return (
        <details className="rounded-lg bg-muted/40 px-3 py-2">
            <summary
                className="cursor-pointer select-none font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                Parser messages ({formatNumber(items.length)})
            </summary>
            <ul
                className="mt-2 flex max-h-80 flex-col gap-0.5 overflow-auto rounded-lg bg-background/60 p-1.5 font-mono text-xs text-muted-foreground">
                {items.map((item, index) => (
                    <li
                        key={`${index}-${item}`}
                        className="rounded-md px-2 py-1 leading-relaxed break-all hover:bg-accent/60 hover:text-accent-foreground"
                    >
                        {item}
                    </li>
                ))}
            </ul>
        </details>
    );
}

function EmptyListNote({children}: { children: ReactNode }) {
    return (
        <p className="rounded-lg bg-muted/40 p-3 text-xs leading-relaxed text-muted-foreground">
            {children}
        </p>
    );
}

/**
 * Server-side configured locations: usually short lists, so no filter or
 * search — just the size and the values, with an explicit note when empty.
 */
function ConfiguredLocationList({
                                    label,
                                    locations,
                                    emptyNote,
                                }: {
    label: string;
    locations: string[];
    emptyNote: string;
}) {
    return (
        <div className="min-w-0 rounded-lg bg-muted/35 p-3">
            <h4
                className="flex flex-wrap items-center gap-1.5 font-mono text-xs font-semibold tracking-wider text-foreground uppercase">
                <span>{label}</span>
                {locations.length > 0 && (
                    <span
                        className="rounded-full bg-muted/60 px-1.5 py-0.5 text-[10px] font-semibold text-muted-foreground normal-case tabular-nums">
            {formatNumber(locations.length)}
          </span>
                )}
            </h4>

            {locations.length > 0 ? (
                <ul className="mt-1.5 flex flex-col gap-1">
                    {locations.map((location, index) => (
                        <li
                            key={`${index}-${location}`}
                            className="rounded-md bg-muted/40 px-2 py-1 font-mono text-xs leading-relaxed break-all text-foreground"
                        >
                            {location}
                        </li>
                    ))}
                </ul>
            ) : (
                <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
                    {emptyNote}
                </p>
            )}
        </div>
    );
}

type ClassGroup = 'Main-class package' | 'Java platform' | 'JDK internal' | 'Other';
type ClassGroupFilter = ClassGroup | 'All';
type ClassLocationKind = 'Directory' | 'Maven JAR' | 'JAR' | 'ZIP';
type ClassLocationFilter = ClassLocationKind | 'All';

function LocatedClassesExplorer({
                                    classes,
                                    applicationPackage,
                                }: {
    classes: string[];
    applicationPackage: string | null;
}) {
    const [selectedGroup, setSelectedGroup] = useState<ClassGroupFilter>('All');
    const [query, setQuery] = useState('');

    const groupOptions = useMemo(() => {
        const counts = new Map<ClassGroup, number>();
        for (const className of classes) {
            const group = getClassGroup(className, applicationPackage);
            counts.set(group, (counts.get(group) ?? 0) + 1);
        }
        const orderedGroups: ClassGroup[] = ['Main-class package', 'Java platform', 'JDK internal', 'Other'];
        return [
            {value: 'All' as const, label: 'All', count: classes.length},
            ...orderedGroups
                .filter((group) => (counts.get(group) ?? 0) > 0)
                .map((group) => ({value: group, label: group, count: counts.get(group) ?? 0})),
        ];
    }, [applicationPackage, classes]);

    const filteredClasses = useMemo(() => {
        const normalizedQuery = query.trim().toLowerCase();
        return classes.filter((className) => {
            if (selectedGroup !== 'All' && getClassGroup(className, applicationPackage) !== selectedGroup) {
                return false;
            }
            return !normalizedQuery || className.toLowerCase().includes(normalizedQuery);
        });
    }, [applicationPackage, classes, query, selectedGroup]);

    if (classes.length === 0) {
        return null;
    }

    const showGroupFilters = groupOptions.length > 1 && (classes.length > 12 || Boolean(applicationPackage));

    return (
        <div className="min-w-0">
            <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                Model classes ({classes.length})
            </h4>
            <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">
                Class names registered in the parser model. Registration does not imply that bytecode
                or sources were resolved for these classes. Grouping is a heuristic: the
                &ldquo;Main-class package&rdquo; group only covers the main class&rsquo;s own package.
            </p>

            {(showGroupFilters || classes.length > 12) && (
                <div className="mt-2 flex flex-col gap-2">
                    {showGroupFilters && (
                        <div role="group" aria-label="Filter model classes by group" className="flex flex-wrap gap-1">
                            {groupOptions.map((option) => (
                                <FilterChip
                                    key={option.value}
                                    label={option.label}
                                    count={option.count}
                                    pressed={selectedGroup === option.value}
                                    accentClassName={option.value === 'All' ? undefined : groupBadgeStyles[option.value]}
                                    onClick={() => setSelectedGroup(option.value)}
                                />
                            ))}
                        </div>
                    )}
                    {classes.length > 12 && (
                        <ListSearchInput
                            label="Filter model classes"
                            value={query}
                            onValueChange={setQuery}
                            placeholder="Filter model classes..."
                        />
                    )}
                </div>
            )}

            {filteredClasses.length > 0 ? (
                <>
                    <div
                        className="mt-2 flex items-center justify-between rounded-t-lg bg-muted px-2.5 py-1.5 font-mono text-[11px] tracking-wider text-muted-foreground uppercase">
                        <span>Class / package</span>
                        <span>Group</span>
                    </div>
                    <ScrollArea
                        className="rounded-b-lg bg-muted/60 **:data-[slot=scroll-area-viewport]:max-h-80">
                        <ul
                            className="flex flex-col gap-0.5 p-1.5 pt-0.5 font-mono text-xs text-muted-foreground">
                            {filteredClasses.map((className, index) => {
                                const group = getClassGroup(className, applicationPackage);
                                const {simpleName, packageName} = splitClassName(className);
                                return (
                                    <li
                                        key={`${index}-${className}`}
                                        className="rounded-md px-2 py-1 leading-relaxed break-all hover:bg-accent"
                                    >
                    <span className="flex items-start justify-between gap-2">
                      <span className="min-w-0">
                        <span className="block font-medium break-all text-foreground">
                          {simpleName}
                        </span>
                          {packageName && <span className="block break-all text-foreground/70">{packageName}</span>}
                      </span>
                      <GroupBadge group={group}/>
                    </span>
                                    </li>
                                );
                            })}
                        </ul>
                    </ScrollArea>
                </>
            ) : (
                <p role="status" className="mt-2 rounded-lg bg-muted/40 p-3 text-xs text-muted-foreground">
                    No entries match your filter.
                </p>
            )}
        </div>
    );
}

function ClassLocationsExplorer({
                                    title,
                                    locations,
                                }: {
    title: string;
    locations: string[];
}) {
    const [selectedKind, setSelectedKind] = useState<ClassLocationFilter>('All');
    const [query, setQuery] = useState('');

    const kindOptions = useMemo(() => {
        const counts = new Map<ClassLocationKind, number>();
        for (const location of locations) {
            const kind = getClassLocationKind(location);
            counts.set(kind, (counts.get(kind) ?? 0) + 1);
        }
        const orderedKinds: ClassLocationKind[] = ['Directory', 'Maven JAR', 'JAR', 'ZIP'];
        return [
            {value: 'All' as const, label: 'All', count: locations.length},
            ...orderedKinds
                .filter((kind) => (counts.get(kind) ?? 0) > 0)
                .map((kind) => ({value: kind, label: kind, count: counts.get(kind) ?? 0})),
        ];
    }, [locations]);

    const filteredLocations = useMemo(() => {
        const normalizedQuery = query.trim().toLowerCase();
        return locations.filter((location) => {
            if (selectedKind !== 'All' && getClassLocationKind(location) !== selectedKind) {
                return false;
            }
            return !normalizedQuery || location.toLowerCase().includes(normalizedQuery);
        });
    }, [locations, query, selectedKind]);

    if (locations.length === 0) {
        return null;
    }

    const showKindFilters = kindOptions.length > 2;

    return (
        <div className="min-w-0">
            <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                {title} ({locations.length})
            </h4>

            {(showKindFilters || locations.length > 12) && (
                <div className="mt-2 flex flex-col gap-2">
                    {showKindFilters && (
                        <div role="group" aria-label="Filter class locations by type" className="flex flex-wrap gap-1">
                            {kindOptions.map((option) => (
                                <FilterChip
                                    key={option.value}
                                    label={option.label}
                                    count={option.count}
                                    pressed={selectedKind === option.value}
                                    accentClassName={option.value === 'All' ? undefined : kindBadgeStyles[option.value]}
                                    onClick={() => setSelectedKind(option.value)}
                                />
                            ))}
                        </div>
                    )}
                    {locations.length > 12 && (
                        <ListSearchInput
                            label="Filter class locations"
                            value={query}
                            onValueChange={setQuery}
                            placeholder="Filter class locations..."
                        />
                    )}
                </div>
            )}

            {filteredLocations.length > 0 ? (
                <>
                    <div
                        className="mt-2 flex items-center justify-between rounded-t-lg bg-muted px-2.5 py-1.5 font-mono text-[11px] tracking-wider text-muted-foreground uppercase">
                        <span>Artifact / parent</span>
                        <span>Type</span>
                    </div>
                    <ScrollArea
                        className="rounded-b-lg bg-muted/60 **:data-[slot=scroll-area-viewport]:max-h-80">
                        <ul
                            className="flex flex-col gap-0.5 p-1.5 pt-0.5 font-mono text-xs text-muted-foreground">
                            {filteredLocations.map((location, index) => {
                                const {name, parent} = splitClassLocation(location);
                                return (
                                    <li key={`${index}-${location}`}
                                        className="rounded-md px-2 py-1 leading-relaxed break-all hover:bg-accent"
                                    >
                    <span className="flex items-start justify-between gap-2">
                      <span className="min-w-0">
                        <span className="block font-medium break-all text-foreground">
                          {name || location}
                        </span>
                          {parent && <span className="block break-all text-foreground/70">{parent}</span>}
                      </span>
                      <KindBadge kind={getClassLocationKind(location)}/>
                    </span>
                                    </li>
                                );
                            })}
                        </ul>
                    </ScrollArea>
                </>
            ) : (
                <p role="status" className="mt-2 rounded-lg bg-muted/40 p-3 text-xs text-muted-foreground">
                    No entries match your filter.
                </p>
            )}
        </div>
    );
}

const groupBadgeStyles: Record<ClassGroup, string> = {
    'Main-class package': 'bg-success/10 text-success',
    'Java platform': 'border border-[#005c78] bg-[#007396] text-white hover:bg-[#005c78]! hover:text-white!',
    'JDK internal': 'border border-[#be6f00] bg-[#ed8b00] text-white hover:bg-[#be6f00]! hover:text-white!',
    Other: 'bg-background text-muted-foreground',
};

const kindBadgeStyles: Record<ClassLocationKind, string> = {
    Directory: 'bg-primary/10 text-primary',
    'Maven JAR': 'border border-[#005a87] bg-[#006da3] text-white hover:bg-[#005a87]! hover:text-white!',
    JAR: 'border border-[#be6f00] bg-[#ed8b00] text-white hover:bg-[#be6f00]! hover:text-white!',
    ZIP: 'border border-border bg-background text-muted-foreground',
};

function TintedBadge({className, children}: { className: string; children: ReactNode }) {
    return (
        <span
            className={cn(
                'shrink-0 rounded-full px-1.5 py-0.5 text-[10px] font-semibold tracking-wide whitespace-nowrap uppercase',
                className,
            )}>
      {children}
    </span>
    );
}

function GroupBadge({group}: { group: ClassGroup }) {
    return (
        <TintedBadge className={groupBadgeStyles[group]}>
            {group === 'Main-class package' ? 'Main-class' : group}
        </TintedBadge>
    );
}

function KindBadge({kind}: { kind: ClassLocationKind }) {
    return <TintedBadge className={kindBadgeStyles[kind]}>{kind}</TintedBadge>;
}

function FilterChip({
                        label,
                        count,
                        pressed,
                        onClick,
                        accentClassName,
                    }: {
    label: string;
    count: number;
    pressed: boolean;
    onClick: () => void;
    accentClassName?: string;
}) {
    const tinted = Boolean(accentClassName);
    return (
        <Button
            type="button"
            variant={tinted ? 'ghost' : pressed ? 'secondary' : 'ghost'}
            size="sm"
            aria-pressed={pressed}
            onClick={onClick}
            className={cn(
                'h-7 px-2 text-xs',
                tinted && accentClassName,
                tinted && pressed && 'ring-1 ring-inset ring-current/40',
            )}
        >
            {label}
            <span className={cn('tabular-nums', tinted ? 'opacity-70' : 'text-muted-foreground')}>
        {formatNumber(count)}
      </span>
        </Button>
    );
}

function ListSearchInput({
                             label,
                             value,
                             onValueChange,
                             placeholder,
                         }: {
    label: string;
    value: string;
    onValueChange: (value: string) => void;
    placeholder: string;
}) {
    return (
        <div className="relative">
            <Search
                aria-hidden="true"
                size={16}
                className="pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-muted-foreground"
            />
            <Input
                type="search"
                aria-label={label}
                value={value}
                onChange={(event) => onValueChange(event.target.value)}
                placeholder={placeholder}
                className="h-9 border-transparent bg-muted/50 pl-8"
            />
        </div>
    );
}

function splitClassName(className: string): { simpleName: string; packageName: string | null } {
    const lastDot = className.lastIndexOf('.');
    return {
        simpleName: lastDot >= 0 ? className.slice(lastDot + 1) : className,
        packageName: lastDot >= 0 ? className.slice(0, lastDot) : null,
    };
}

function splitClassLocation(location: string): { name: string; parent: string | null } {
    const trimmed = location.replace(/[\\/]+$/, '');
    const separatorIndex = Math.max(trimmed.lastIndexOf('\\'), trimmed.lastIndexOf('/'));
    return {
        name: separatorIndex >= 0 ? trimmed.slice(separatorIndex + 1) : trimmed,
        parent: separatorIndex > 0 ? trimmed.slice(0, separatorIndex) : null,
    };
}

function getClassLocationKind(location: string): ClassLocationKind {
    const normalized = location.replaceAll('\\', '/').toLowerCase();
    if (normalized.endsWith('.jar')) {
        return normalized.includes('/.m2/repository/') ? 'Maven JAR' : 'JAR';
    }
    if (normalized.endsWith('.zip')) {
        return 'ZIP';
    }
    return 'Directory';
}

function getClassGroup(className: string, applicationPackage: string | null): ClassGroup {
    if (applicationPackage && (className === applicationPackage || className.startsWith(`${applicationPackage}.`))) {
        return 'Main-class package';
    }
    if (className.startsWith('java.') || className.startsWith('javax.')) {
        return 'Java platform';
    }
    if (className.startsWith('jdk.') || className.startsWith('sun.') || className.startsWith('com.sun.')
    ) {
        return 'JDK internal';
    }
    return 'Other';
}

/**
 * Human-readable rendering of the report's epoch-millisecond base timestamp.
 * Zero (absent) and unparseable values degrade to an em-dash instead of a
 * fabricated date; the raw epoch value stays in the API, not in the UI.
 */
function formatBaseTimestamp(value: number): string {
    if (value > 0) {
        const date = new Date(value);
        if (!Number.isNaN(date.getTime())) {
            return formatLocalTimestamp(date.toISOString());
        }
    }
    return '—';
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
