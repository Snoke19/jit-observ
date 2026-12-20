import {useState} from 'react';
import {useLoaderData, useParams, useRevalidator} from 'react-router';
import type {CompilationTimelineEvent, MethodOption} from '@/lib/api/types.ts';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {compilationTimelineLoader} from './compilationTimelineLoader.ts';
import {useMethodOptions} from './hooks/useMethodOptions.ts';
import {CompilationTimelineView} from './view/CompilationTimelineChartView.tsx';
import {MethodSelector} from './view/MethodSelector.tsx';

export default function CompilationTimelineSection() {
    const data = useLoaderData<typeof compilationTimelineLoader>();
    const revalidate = useRevalidator();
    const {workspaceId, sessionId} = useParams();

    if (data.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compilation timeline needs a completed session report."
                onRetry={() => revalidate.revalidate()}
            />
        );
    }

    return <CompilationTimelineReport key={`${workspaceId ?? ''}/${sessionId ?? ''}`} events={data.events}/>;
}

type CompilationTimelineReportProps = {
    events: CompilationTimelineEvent[];
};

function CompilationTimelineReport({events}: CompilationTimelineReportProps) {
    const {workspaceId, sessionId} = useParams();
    if (!workspaceId || !sessionId) {
        throw new Error('CompilationTimelineSection rendered outside its route: workspaceId and sessionId are required');
    }

    const [selectedMethod, setSelectedMethod] = useState<MethodOption | null>(null);
    const [optionsRequested, setOptionsRequested] = useState(false);
    const methodOptions = useMethodOptions(workspaceId, sessionId, optionsRequested);
    const selectedMethodHref = selectedMethod
        ? `/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/${encodeURIComponent(selectedMethod.methodId)}`
        : null;

    return (
        <CompilationTimelineView
            events={events}
            selectedMethod={selectedMethod}
            selectedMethodHref={selectedMethodHref}
            methodSelector={
                <MethodSelector
                    state={methodOptions.state}
                    search={methodOptions.search}
                    selectedMethod={selectedMethod}
                    onSelect={setSelectedMethod}
                    onSearchChange={methodOptions.setSearch}
                    onLoadMore={methodOptions.loadMore}
                    onOpen={() => setOptionsRequested(true)}
                />
            }
        />
    );
}
