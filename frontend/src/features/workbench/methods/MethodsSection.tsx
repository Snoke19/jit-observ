import {useMemo} from 'react';
import {useLoaderData, useRevalidator} from 'react-router';
import {ChevronDown, TriangleAlert} from 'lucide-react';
import {deriveMethodSummaries} from './method-summary.ts';
import {methodsLoader} from './methodsLoader.ts';
import {useMethodsQuery} from './hooks/useMethodsQuery.ts';
import {MethodsStats} from './components/MethodsStats.tsx';
import {MethodsTable} from './components/MethodsTable.tsx';
import {MethodsToolbar} from './components/MethodsToolbar.tsx';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible.tsx';

export default function MethodsSection() {
    const data = useLoaderData<typeof methodsLoader>();
    const revalidate = useRevalidator();

    const report = data.kind === 'report' ? data.report : null;
    const summaries = useMemo(() => (report ? deriveMethodSummaries(report) : []), [report]);

    const {
        query, setQuery,
        compiler, setCompiler,
        sort, toggleSort,
        visibleSummaries,
    } = useMethodsQuery(summaries);

    if (data.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compiled-methods analysis needs a completed session report."
                onRetry={() => revalidate.revalidate()}
            />
        );
    }

    const loadedReport = data.report;
    const hasActiveFilters = query.trim() !== '' || compiler !== 'all';

    const clearFilters = () => {
        setQuery('');
        setCompiler('all');
    };

    const hasMethods = summaries.length > 0;
    const showTable = hasMethods && visibleSummaries.length > 0;

    return (
        <div className="flex flex-col gap-4">
            <MethodsStats report={loadedReport}/>

            {loadedReport.warnings.length > 0 && (
                <Collapsible defaultOpen={false} className="rounded-xl bg-warning/10 text-warning">
                    <CollapsibleTrigger
                        className="group flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-3.5 py-2.5 text-left transition-colors hover:bg-warning/15">
                        <TriangleAlert size={16} aria-hidden="true" className="shrink-0"/>
                        <span className="flex-1 text-xs font-medium">
                            {loadedReport.warnings.length === 1
                                ? '1 report warning'
                                : `${loadedReport.warnings.length} report warnings`}
                        </span>
                        <ChevronDown size={16} aria-hidden="true"
                                     className="shrink-0 transition-transform duration-200 group-data-panel-open:rotate-180"/>
                    </CollapsibleTrigger>
                    <CollapsibleContent
                        className="h-(--collapsible-panel-height) overflow-hidden transition-[height] duration-200
                        ease-out data-ending-style:h-0 data-starting-style:h-0">
                        <ul className="flex list-disc flex-col gap-1 px-3.5 pb-3 pl-8 text-xs leading-relaxed">
                            {loadedReport.warnings.map((warning, index) => (
                                <li key={`${index}-${warning.slice(0, 24)}`}>{warning}</li>
                            ))}
                        </ul>
                    </CollapsibleContent>
                </Collapsible>
            )}

            <TableCard className="w-full">
                <div className="min-w-0">
                    <MethodsToolbar
                        query={query}
                        onQueryChange={setQuery}
                        compiler={compiler}
                        onCompilerChange={setCompiler}
                        hasActiveFilters={hasActiveFilters}
                        onClearFilters={clearFilters}
                        countVisible={visibleSummaries.length}
                        countTotal={summaries.length}
                    />

                    {!hasMethods && (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No compilation attempts were recorded for this session.
                        </div>
                    )}
                    {hasMethods && !showTable && (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No methods match the current search and filters.
                        </div>
                    )}
                    {showTable && (
                        <MethodsTable summaries={visibleSummaries} sort={sort} onSortToggle={toggleSort}/>
                    )}
                </div>
            </TableCard>
        </div>
    );
}
