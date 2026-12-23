import {useLoaderData, useOutlet} from 'react-router';
import {methodsLoader} from './methodsLoader.ts';
import {usePagination} from '@/hooks/usePagination.ts';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import {StatisticsPanel} from '@/features/workbench/methods/view/StatisticsPanel.tsx';
import {MethodsTable} from '@/features/workbench/methods/view/MethodsTable.tsx';

export default function MethodsSection() {
    const data = useLoaderData<typeof methodsLoader>();
    const outlet = useOutlet();
    const pagination = usePagination(data.pagination);

    if (outlet) return outlet;

    return (
        <div className="flex min-h-0 flex-1 flex-col gap-4">
            <StatisticsPanel/>
            <TableCard className="flex min-h-0 min-w-0 w-full flex-1 flex-col">
                <MethodsTable methods={data.report.methods} pagination={pagination}/>
            </TableCard>
        </div>
    );
}
