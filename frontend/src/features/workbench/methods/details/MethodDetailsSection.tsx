import {useLoaderData} from 'react-router';
import type {methodLoader} from './methodLoader.ts';
import {MethodDetails} from "@/features/workbench/methods/details/view/MethodDetails.tsx";

export default function MethodDetailsSection() {
    const {method} = useLoaderData<typeof methodLoader>();

    return <MethodDetails method={method}/>;
}
