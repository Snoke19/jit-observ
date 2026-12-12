import type {CompiledMethodInfo} from '@/lib/api/types.ts';
import MethodTimeline from "@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx";
import {MethodSummary} from "@/features/workbench/methods/details/view/MethodSummary.tsx";

type MethodDetailsProps = {
    method: CompiledMethodInfo;
};

export function MethodDetails({method}: MethodDetailsProps) {
    const entries = method.compilationTimelineEntries;

    return (
        <div className="flex flex-col gap-4 pb-5">
            <MethodSummary method={method}/>
            <MethodTimeline key={method.methodId} entries={entries}/>
        </div>
    );
}
