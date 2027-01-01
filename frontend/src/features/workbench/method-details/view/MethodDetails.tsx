import type {CompiledMethodInfo, MethodBytecodeMetrics} from '@/lib/api/types.ts';
import {MethodSummary} from "@/features/workbench/method-details/view/MethodSummary.tsx";
import MethodTimeline from "@/features/workbench/method-details/view/timeline/MethodTimeline.tsx";

type MethodDetailsProps = {
    method: CompiledMethodInfo;
    bytecodeMetrics: MethodBytecodeMetrics;
};

export function MethodDetails({method, bytecodeMetrics}: MethodDetailsProps) {
    return (
        <div className="flex flex-col gap-4 pb-5">
            <MethodSummary method={method} bytecodeMetrics={bytecodeMetrics}/>
            <MethodTimeline key={method.methodId} entries={method.compilationTimelineEntries}/>
        </div>
    );
}
