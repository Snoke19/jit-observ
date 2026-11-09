import type {ReactNode} from 'react';

/**
 * Scroll + padding wrapper for ordinary (non-workbench) pages.
 * Full-height views such as the session workbench should not use this;
 * they manage their own layout inside the space RootLayout gives them.
 */
export function PageContainer({children}: { children: ReactNode }) {
    return (
        <div className="min-h-0 flex-1 overflow-auto px-3 py-3 sm:px-4 sm:py-4">
            <div className="flex w-full flex-col gap-4">
                {children}
            </div>
        </div>
    );
}
