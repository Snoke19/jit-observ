import {redirect} from 'react-router';
import type {CompiledMethodsReport, PaginationMeta} from "@/lib/api/types.ts";
import {getCompiledMethods} from "@/lib/api/methods.ts";
import {parsePageRequest, withPage} from '@/lib/pagination.ts';
import {createSessionLoader, loadReportOrUnavailable} from '@/features/workbench/loaderUtils.ts';

export const METHODS_ROUTE_ID = 'methods';

export type MethodsLoaderData =
    | {
    kind: 'report';
    report: CompiledMethodsReport;
    pagination: PaginationMeta;
}
    | { kind: 'unavailable' };

export const methodsLoader = createSessionLoader(
    async ({workspaceId, sessionId, request}): Promise<MethodsLoaderData> => {
        const searchParams = new URL(request.url).searchParams;
        const packageFilter = searchParams.get('packageFilter') ?? undefined;
        const search = searchParams.get('search') ?? undefined;
        const {limit, offset} = parsePageRequest(searchParams);

        const result = await loadReportOrUnavailable(() =>
            getCompiledMethods(workspaceId, sessionId, request.signal, packageFilter, search, limit, offset),
        );
        if (result.kind === 'unavailable') {
            return {kind: 'unavailable'};
        }

        const page = result.report;
        const {total, totalPages} = page.pagination;
        if (offset > 0 && (total === 0 || offset >= total)) {
            const url = new URL(request.url);
            const lastPage = total === 0 ? 0 : Math.max(totalPages - 1, 0);
            throw redirect(`${url.pathname}?${withPage(url.searchParams, lastPage, limit).toString()}`);
        }
        return {kind: 'report', report: page.data, pagination: page.pagination};
    },
);