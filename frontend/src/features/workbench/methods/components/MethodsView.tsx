import type {CompiledMethodsReport, CompiledMethodsStatistics, PackageOption} from '@/lib/api/types.ts';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import {StatisticsPanel} from './StatisticsPanel.tsx';
import {MethodsTable} from './MethodsTable.tsx';
import {MethodsFilterInput} from './MethodsFilterInput.tsx';
import type {PaginationControls} from "@/hooks/usePagination.ts";

type MethodsViewProps = {
    report: CompiledMethodsReport;
    pagination: PaginationControls;
    statistics: CompiledMethodsStatistics;
    packages: readonly PackageOption[];
    packagesLoading: boolean;
    query: string;
    packageTokens: readonly string[];
    onApplyQuery: (value: string) => void;
    onSelectPackage: (token: string) => void;
    onRemovePackage: (token: string) => void;
    onClearFilters: () => void;
};

export function MethodsView({
                                report,
                                pagination,
                                statistics,
                                packages,
                                packagesLoading,
                                query,
                                packageTokens,
                                onApplyQuery,
                                onSelectPackage,
                                onRemovePackage,
                                onClearFilters,
                            }: MethodsViewProps) {
    const hasActiveFilters = packageTokens.length > 0 || query.trim() !== '';

    return (
        <div className="flex min-h-0 flex-1 flex-col gap-4">
            <StatisticsPanel statistics={statistics}/>
            <TableCard className="flex min-h-0 min-w-0 w-full flex-1 flex-col">
                <div className="flex items-center bg-muted/50 px-3 py-3">
                    <MethodsFilterInput
                        appliedQuery={query}
                        onApplyQuery={onApplyQuery}
                        packages={packages}
                        packagesLoading={packagesLoading}
                        selected={packageTokens}
                        onSelect={onSelectPackage}
                        onRemove={onRemovePackage}
                        onClear={onClearFilters}
                        countVisible={pagination.total}
                    />
                </div>
                {report.methods.length === 0 ? (
                    <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                        {pagination.total === 0 && !hasActiveFilters
                            ? 'No compilation attempts were recorded for this session.'
                            : 'No methods match the current search and filters.'}
                    </div>
                ) : null}
                {report.methods.length > 0 ? (
                    <MethodsTable
                        methods={report.methods}
                        pagination={pagination}
                    />
                ) : null}
            </TableCard>
        </div>
    );
}
