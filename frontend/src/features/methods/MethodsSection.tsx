import {useMemo, useState} from 'react';
import {GitMerge} from 'lucide-react';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import {Badge} from '@/components/ui/badge.tsx';
import {formatCount} from '@/lib/format.ts';
import {useAnalysisOutletContext} from '../workbench/analysis-outlet-context.ts';
import {useCompiledMethods} from './hooks/useCompiledMethods.ts';
import {availableLevels, deriveMethodSummaries, methodKey, type MethodSummary} from './method-summary.ts';
import {useMethodsQuery} from './hooks/useMethodsQuery.ts';
import {MethodsStats} from './components/MethodsStats.tsx';
import {MethodsTable} from './components/MethodsTable.tsx';
import {MethodsToolbar} from './components/MethodsToolbar.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';

/**
 * Compiled Methods section: aggregates from the methods report plus the
 * searchable/sortable/filterable method explorer with a compilation-history
 * detail panel. The report is fetched per section — the workbench shell only
 * provides the session identity.
 */
export function MethodsSection() {
    const {workspaceId, sessionId} = useAnalysisOutletContext();
    const {state, reload} = useCompiledMethods(workspaceId, sessionId);
    const [selected, setSelected] = useState<MethodSummary | null>(null);

    const summaries = useMemo(
        () => (state.status === 'success' ? deriveMethodSummaries(state.report) : []),
        [state],
    );
    const levels = useMemo(() => availableLevels(summaries), [summaries]);

    const {
        query, setQuery,
        compiler, setCompiler,
        level, setLevel,
        status, setStatus,
        sort, toggleSort,
        visibleSummaries,
    } = useMethodsQuery(summaries);

    if (state.status === 'loading') {
        return <ListStatus status={{state: 'loading', loadingText: 'Loading compiled methods...'}}/>;
    }

    if (state.status === 'error') {
        return (
            <ListStatus
                status={{state: 'error', message: state.message, onRetry: reload}}
                showRetry={!state.notFound}
            />
        );
    }

    if (state.status === 'unavailable') {
        return (
            <ListStatus
                status={{state: 'error', message: state.message, onRetry: reload}}
                showRetry
            />
        );
    }

    const report = state.report;
    const hasActiveFilters = query.trim() !== '' || compiler !== 'all' || level !== 'all' || status !== 'all';

    const clearFilters = () => {
        setQuery('');
        setCompiler('all');
        setLevel('all');
        setStatus('all');
    };

    return (
        <div className="flex flex-col gap-4">
            <header className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0">
                    <div className="flex items-center gap-2">
                        <span
                            className="flex size-8 shrink-0 items-center justify-center rounded-md bg-card text-primary">
                            <GitMerge aria-hidden="true" size={18}/>
                        </span>
                        <h1 className="text-lg font-semibold">Compiled Methods</h1>
                        <Badge variant="secondary" className="font-mono"
                               title="Distinct methods with at least one emitted nmethod">
                            {formatCount(report.compiledMemberCount)}
                        </Badge>
                    </div>
                </div>
            </header>

            <MethodsStats report={report}/>

            {report.warnings.length > 0 && (
                <div className="flex flex-col gap-1.5 rounded-xl border border-warning/30 bg-warning/5 px-3 py-2.5"
                     role="note" aria-label="Report warnings">
                    {report.warnings.map((warning, index) => (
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

                    {summaries.length === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No compilation attempts were recorded for this session.
                        </div>
                    ) : visibleSummaries.length === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No methods match the current search and filters.
                        </div>
                    ) : (
                        <MethodsTable
                            summaries={visibleSummaries}
                            sort={sort}
                            onSortToggle={toggleSort}
                            selectedKey={selected ? methodKey(selected.method) : null}
                            onSelect={setSelected}
                        />
                    )}
                </div>
            </TableCard>
        </div>
    );
}
