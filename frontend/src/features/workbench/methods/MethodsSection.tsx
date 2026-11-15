import {useMemo} from 'react';
import {useLoaderData, useRevalidator} from 'react-router';
import {GitMerge} from 'lucide-react';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {resolveListStatus, shouldShowListTable} from '@/components/common/status-panel/list-status.ts';
import {Badge} from '@/components/ui/badge.tsx';
import {formatCount} from '@/lib/format.ts';
import {availableLevels, deriveMethodSummaries} from './method-summary.ts';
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
    const levels = useMemo(() => availableLevels(summaries), [summaries]);

    const {
        query, setQuery,
        compiler, setCompiler,
        level, setLevel,
        status, setStatus,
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
    const hasActiveFilters = query.trim() !== '' || compiler !== 'all' || level !== 'all' || status !== 'all';

    const clearFilters = () => {
        setQuery('');
        setCompiler('all');
        setLevel('all');
        setStatus('all');
    };

    const listStatus = resolveListStatus(
        summaries.length === 0 ? {state: 'empty'} : undefined,
        visibleSummaries.length === 0 ? {state: 'no-results'} : undefined,
    );
    const showTable = shouldShowListTable(listStatus);

    return (
        <div className="flex flex-col gap-4">
            <header className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0">
                    <div className="flex items-center gap-2">
                        <span
                            className="flex size-8 shrink-0 items-center justify-center rounded-md bg-card text-primary">
                            <GitMerge size={18}/>
                        </span>
                        <h1 className="text-lg font-semibold">Compiled Methods</h1>
                        <Badge variant="secondary" className="font-mono"
                               title="Distinct methods with at least one emitted nmethod">
                            {formatCount(loadedReport.compiledMemberCount)}
                        </Badge>
                    </div>
                </div>
            </header>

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
                        levels={levels}
                        level={level}
                        onLevelChange={setLevel}
                        status={status}
                        onStatusChange={setStatus}
                        hasActiveFilters={hasActiveFilters}
                        onClearFilters={clearFilters}
                        countVisible={visibleSummaries.length}
                        countTotal={summaries.length}
                    />

                    <ListStatus
                        status={listStatus}
                        emptyContent={
                            <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                                No compilation attempts were recorded for this session.
                            </div>
                        }
                        noResultsContent={
                            <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                                No methods match the current search and filters.
                            </div>
                        }
                    />
                    {showTable && (
                        <MethodsTable summaries={visibleSummaries} sort={sort} onSortToggle={toggleSort}/>
                    )}
                </div>
            </TableCard>
        </div>
    );
}
