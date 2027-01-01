import type {ParserInfo} from '@/lib/api/types.ts';
import {Separator} from "@/components/ui/separator.tsx";
import {LogSourceJvm} from "@/features/workbench/overview/views/LogSourceJvm.tsx";
import {Glance} from "@/features/workbench/overview/views/Glance.tsx";
import {DiagnosticsSection} from "@/features/workbench/overview/views/DiagnosticsSection.tsx";
import {JitCompilationStatistics} from "@/features/workbench/overview/views/JitCompilationStatistics.tsx";

export function ParserReportView({info, workspaceId, sessionId}: {
    info: ParserInfo; workspaceId: string; sessionId: string;
}) {
    const parseErrorItems = info.parseErrors;

    return (
        <div className="flex flex-col gap-3">
            <Separator/>
            <Glance info={info} parseErrorItems={parseErrorItems}/>
            <Separator/>
            <JitCompilationStatistics workspaceId={workspaceId} sessionId={sessionId}/>
            <Separator/>
            <LogSourceJvm info={info}/>
            <Separator/>
            <DiagnosticsSection info={info} parseErrorItems={parseErrorItems}/>
            <Separator/>
        </div>
    );
}