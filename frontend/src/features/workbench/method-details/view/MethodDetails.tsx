import type {CompiledMethodInfo} from '@/lib/api/types.ts';
import {MethodSummary} from "@/features/workbench/method-details/view/MethodSummary.tsx";
import MethodTimeline from "@/features/workbench/method-details/view/timeline/MethodTimeline.tsx";

type MethodDetailsProps = {
    method: CompiledMethodInfo;
};

export function MethodDetails({method}: MethodDetailsProps) {
    return (
        <div className="flex flex-col gap-4 pb-5">
            <MethodSummary method={method}/>
            <MethodTimeline key={method.methodId} entries={method.compilationTimelineEntries}/>
        </div>
    );
}
