import {useLoaderData, useRevalidator} from 'react-router';
import type {CompiledMethod} from '@/lib/api/types.ts';
import {methodsLoader} from './methodsLoader.ts';
import {useMethodsQuery} from './hooks/useMethodsQuery.ts';
import {MethodsStats} from './components/MethodsStats.tsx';
import {MethodsTable} from './components/MethodsTable.tsx';
import {MethodsToolbar} from './components/MethodsToolbar.tsx';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';

const EMPTY_METHODS: readonly CompiledMethod[] = [];

export default function MethodsSection() {
    const data = useLoaderData<typeof methodsLoader>();
    const revalidator = useRevalidator();
    const methods = data.kind === 'report' ? data.report.methods : EMPTY_METHODS;
    const {query, setQuery, sort, toggleSort, visibleMethods} = useMethodsQuery(methods);

    if (data.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compiled-methods analysis needs a completed session report."
                onRetry={() => revalidator.revalidate()}
            />
        );
    }

    return (
        <div className="flex flex-col gap-4">
            <MethodsStats report={data.report}/>
            <TableCard className="w-full">
                <div className="min-w-0">
                    <MethodsToolbar
                        query={query}
                        onQueryChange={setQuery}
                        hasActiveFilters={query.trim() !== ''}
                        onClearFilters={() => setQuery('')}
                        countVisible={visibleMethods.length}
                        countTotal={methods.length}
                    />
                    {methods.length === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No compilation attempts were recorded for this session.
                        </div>
                    ) : visibleMethods.length === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No methods match the current search and filters.
                        </div>
                    ) : (
                        <MethodsTable methods={visibleMethods} sort={sort} onSortToggle={toggleSort}/>
                    )}
                </div>
            </TableCard>
        </div>
    );
}
