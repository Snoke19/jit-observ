import {useState} from 'react';
import {useLoaderData, useParams, useRevalidator} from 'react-router';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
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

    const [selectedMethodId, setSelectedMethodId] = useState('');
    const [optionsRequested, setOptionsRequested] = useState(false);
    const optionsState = useMethodOptions(workspaceId, sessionId, optionsRequested);
    const selectedMethod = optionsState.kind === 'ready'
        ? optionsState.options.find(option => option.methodId === selectedMethodId) ?? null
        : null;
    const selectedMethodHref = selectedMethod
        ? `/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/methods/${encodeURIComponent(selectedMethod.methodId)}`
        : null;

    return (
        <CompilationTimelineView
            events={events}
            selectedMethod={selectedMethod}
            selectedMethodHref={selectedMethodHref}
            methodSelector={
                <MethodSelector state={optionsState} value={selectedMethodId} onChange={setSelectedMethodId}
                                onOpen={() => setOptionsRequested(true)}/>
            }
        />
    );
}
