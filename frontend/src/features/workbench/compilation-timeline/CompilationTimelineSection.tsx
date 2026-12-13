import {useLoaderData, useRevalidator} from 'react-router';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {compilationTimelineLoader} from './compilationTimelineLoader.ts';
import {CompilationTimelineView} from './view/CompilationTimelineView.tsx';

export default function CompilationTimelineSection() {
    const data = useLoaderData<typeof compilationTimelineLoader>();
    const revalidate = useRevalidator();

    if (data.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compilation timeline needs a completed session report."
                onRetry={() => revalidate.revalidate()}
            />
        );
    }

    return <CompilationTimelineView events={data.events}/>;
}
