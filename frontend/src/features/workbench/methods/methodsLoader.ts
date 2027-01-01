import {redirect} from 'react-router';
import type {CompiledMethodsReport, PaginationMeta} from "@/lib/api/types.ts";
import {getCompiledMethods} from "@/lib/api/methods.ts";
import {parsePageRequest, withPage} from '@/lib/pagination.ts';
import {parseMethodsSort} from './methodsSort.ts';
import {createSessionLoader} from '@/features/workbench/loaderUtils.ts';

export const METHODS_ROUTE_ID = 'methods';

export type MethodsLoaderData = {
    report: CompiledMethodsReport;
    pagination: PaginationMeta;
}

export const methodsLoader = createSessionLoader(
    async ({workspaceId, sessionId, request}): Promise<MethodsLoaderData> => {
        const searchParams = new URL(request.url).searchParams;
        const packageFilter = searchParams.get('packageFilter') ?? undefined;
        const search = searchParams.get('search') ?? undefined;
        const {limit, offset} = parsePageRequest(searchParams);
        const sort = parseMethodsSort(searchParams);

        const page = await getCompiledMethods(
            workspaceId,
            sessionId,
            request.signal,
            packageFilter,
            search,
            limit,
            offset,
            sort?.key,
            sort?.direction,
        );

        const {total, totalPages} = page.pagination;

        if (offset > 0 && (total === 0 || offset >= total)) {
            const url = new URL(request.url);
            const lastPage = Math.max(totalPages - 1, 0);

            throw redirect(`${url.pathname}?${withPage(url.searchParams, lastPage, limit).toString()}`);
        }

        return {
            report: page.data,
            pagination: page.pagination,
        };
    },
);
