import type {ReactNode} from 'react';

export function PageContainer({children}: { children: ReactNode }) {
    return (
        <div className="min-h-0 flex-1 overflow-auto px-3 py-3 sm:px-4 sm:py-4">
            <div className="flex w-full flex-col gap-4">
                {children}
            </div>
        </div>
    );
}
