import {Popover as PopoverPrimitive} from "@base-ui/react/popover"
import {cn} from "cn"

function Popover({...props}: PopoverPrimitive.Root.Props) {
    return <PopoverPrimitive.Root data-slot="popover" {...props} />
}

function PopoverTrigger({...props}: PopoverPrimitive.Trigger.Props) {
    return <PopoverPrimitive.Trigger data-slot="popover-trigger" {...props} />
}

function PopoverContent({
                            className,
                            side = "bottom",
                            sideOffset = 6,
                            align = "start",
                            alignOffset = 0,
                            anchor,
                            children,
                            ...props
                        }: PopoverPrimitive.Popup.Props &
    Pick<PopoverPrimitive.Positioner.Props, "align" | "alignOffset" | "side" | "sideOffset" | "anchor">) {
    return (
        <PopoverPrimitive.Portal>
            <PopoverPrimitive.Positioner
                anchor={anchor}
                align={align}
                alignOffset={alignOffset}
                side={side}
                sideOffset={sideOffset}
                className="isolate z-50"
            >
                <PopoverPrimitive.Popup
                    data-slot="popover-content"
                    className={cn(
                        "z-50 w-(--anchor-width) origin-(--transform-origin) rounded-lg border border-border",
                        "bg-popover text-popover-foreground shadow-lg",
                        "data-open:animate-in data-open:fade-in-0 data-open:zoom-in-95",
                        "data-closed:animate-out data-closed:fade-out-0 data-closed:zoom-out-95",
                        className
                    )}
                    {...props}
                >
                    {children}
                </PopoverPrimitive.Popup>
            </PopoverPrimitive.Positioner>
        </PopoverPrimitive.Portal>
    )
}

export {Popover, PopoverTrigger, PopoverContent}
