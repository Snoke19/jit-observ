import {ReportSection} from "@/features/workbench/overview/components/ReportSection.tsx";
import {StatItem} from "@/features/workbench/overview/components/StatItem.tsx";
import {formatNumber} from "@/lib/format.ts";
import {CheckCircle2, TriangleAlert} from "lucide-react";
import type {ParserInfoErrorItemsProps} from "@/features/workbench/overview/components/types.ts";
import {useFilter} from "@/hooks/useFilter";
import {SearchInput} from "@/features/workbench/overview/components/SearchInput.tsx";
import {NoFilterResults} from "@/features/workbench/overview/components/NoFilterResults.tsx";
import {cn} from "cn";

export function DiagnosticsSection({info, parseErrorItems}: ParserInfoErrorItemsProps) {
    const errorCount = parseErrorItems.length;
    const configWarningCount = info.configurationWarnings.length;
    const parserWarningCount = info.parserWarnings.length;
    const hasHiddenClassWarning = info.hiddenClassWarningNeeded || Boolean(info.hiddenClassWarning);
    const hasDiagnostics = errorCount > 0 || configWarningCount > 0 || parserWarningCount > 0 ||
        hasHiddenClassWarning || info.parserMessages.length > 0;

    return (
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
                        <DiagnosticsList label="Parse errors" items={parseErrorItems} tone="error"/>
                    )}
                    {configWarningCount > 0 && (
                        <DiagnosticsList label="Configuration warnings" items={info.configurationWarnings}
                                         tone="warning"/>
                    )}
                    {parserWarningCount > 0 && (
                        <DiagnosticsList label="Parser warnings" items={info.parserWarnings} tone="warning"/>
                    )}
                    {info.parserMessages.length > 0 && (
                        <DiagnosticsList label="Parser messages" items={info.parserMessages}/>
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
    );
}

type InfoListTone = 'default' | 'error' | 'warning';

type InfoListProps = {
    label: string;
    items: string[];
    total?: number;
    tone?: InfoListTone;
};

const SEARCH_THRESHOLD = 12;

const getItemSearchText = (item: string) => item;

function DiagnosticsList({label, items, total = items.length, tone = 'default'}: InfoListProps) {
    const {filterQuery, setFilterQuery, visibleItems} = useFilter(items, getItemSearchText);

    if (total === 0) return null;

    const showSearch = items.length > SEARCH_THRESHOLD;
    const filterLabel = label.toLowerCase();

    return (
        <div className="min-w-0">
            <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                {label} ({total})
            </h4>

            {showSearch && (
                <div className="mt-2">
                    <SearchInput
                        label={`Filter ${filterLabel}`}
                        value={filterQuery}
                        onValueChange={setFilterQuery}
                        placeholder={`Filter ${filterLabel}...`}
                    />
                </div>
            )}

            {visibleItems.length > 0 ? (
                <InfoListItems items={visibleItems} tone={tone}/>
            ) : (
                <NoFilterResults/>
            )}
        </div>
    );
}

const TONE_CLASSNAME: Record<InfoListTone, string> = {
    default: 'bg-muted/40 text-muted-foreground',
    error: 'bg-destructive/5 text-destructive',
    warning: 'bg-warning/10 text-warning',
};

function InfoListItems({items, tone}: { items: string[]; tone: InfoListTone }) {
    return (
        <ul className={cn(
            'mt-2 flex max-h-80 flex-col gap-0.5 overflow-auto rounded-lg p-1.5 font-mono text-xs',
            TONE_CLASSNAME[tone],
        )}>
            {items.map((item, index) => (
                <li
                    key={`${index}-${item}`}
                    className="rounded-md px-2 py-1 leading-relaxed break-all hover:bg-accent/60 hover:text-accent-foreground"
                >
                    {item}
                </li>
            ))}
        </ul>
    );
}