import type {LoaderFunctionArgs} from 'react-router';
import {ApiError} from "@/lib/api/client.ts";

export type RouteLoader<TData> = (args: LoaderFunctionArgs) => Promise<TData>;

export type RouteLoaderContext<TParam extends string> =
    Record<TParam, string> & { request: Request };

export type CreateRouteLoaderOptions<TParam extends string, TData> = {
    requiredParams: readonly TParam[];
    missingParamsMessage: string;
    fetchRouteData: (context: RouteLoaderContext<TParam>) => Promise<TData>;
    /** When provided, a REPORT_READ_FAILED ApiError resolves to this value. */
    reportUnavailableResult?: TData;
};

// TODO: improve error handling and better abstraction
/**
 * Builds a route loader that validates required route params, injects them
 * and the router request into the fetcher, and optionally maps missing
 * reports to a loader-specific unavailable result.
 */
export function createRouteLoader<TParam extends string, TData>({
                                                                    requiredParams,
                                                                    missingParamsMessage,
                                                                    fetchRouteData,
                                                                    reportUnavailableResult,
                                                                }: CreateRouteLoaderOptions<TParam, TData>): RouteLoader<TData> {

    return async ({params, request}: LoaderFunctionArgs): Promise<TData> => {
        const resolved = {} as Record<TParam, string>;
        for (const param of requiredParams) {
            const value = params[param];
            if (!value) {
                throw new ApiError('INVALID_REQUEST', missingParamsMessage, 400);
            }
            resolved[param] = value;
        }

        try {
            return await fetchRouteData({...resolved, request});
        } catch (error) {
            if (reportUnavailableResult !== undefined && error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
                return reportUnavailableResult;
            }
            throw error;
        }
    };
}
