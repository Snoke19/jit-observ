import type {ReactNode} from "react";
import {cn} from "cn";

export function TintedBadge({className, children}: { className: string; children: ReactNode }) {
    return (
        <span
            className={cn(
                'shrink-0 rounded-full px-1.5 py-0.5 text-[10px] font-semibold tracking-wide whitespace-nowrap uppercase',
                className
            )}>
      {children}
    </span>
    );
}