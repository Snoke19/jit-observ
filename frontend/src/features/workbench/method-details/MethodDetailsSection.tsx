import {useLoaderData} from 'react-router';
import type {methodLoader} from './methodLoader.ts';
import {MethodDetails} from "@/features/workbench/method-details/view/MethodDetails.tsx";

export default function MethodDetailsSection() {
    const {method, bytecodeMetrics} = useLoaderData<typeof methodLoader>();

    return <MethodDetails method={method} bytecodeMetrics={bytecodeMetrics}/>;
}
