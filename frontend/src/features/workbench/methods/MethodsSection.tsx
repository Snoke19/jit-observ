import {useMemo} from 'react';
import {useLoaderData, useRevalidator} from 'react-router';
import {deriveMethodSummaries} from './method-summary.ts';
import {methodsLoader} from './methodsLoader.ts';
import {useMethodsQuery} from './hooks/useMethodsQuery.ts';
import {MethodsStats} from './components/MethodsStats.tsx';
import {MethodsTable} from './components/MethodsTable.tsx';
import {MethodsToolbar} from './components/MethodsToolbar.tsx';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';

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
                <div className="flex flex-col gap-1.5 rounded-xl border border-warning/30 bg-warning/5 px-3 py-2.5"
                     role="note" aria-label="Report warnings">
                    {loadedReport.warnings.map((warning, index) => (
                        <p key={`${index}-${warning.slice(0, 24)}`} className="text-xs leading-relaxed text-warning">
                            {warning}
                        </p>
                    ))}
                </div>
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
