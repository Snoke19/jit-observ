import {type ReactNode, useMemo, useState} from "react";
import {ScrollArea} from "@/components/ui/scroll-area.tsx";
import {Search} from "lucide-react";
import {Input} from "@/components/ui/input.tsx";
import {cn} from "cn";
import {formatNumber} from "@/lib/format.ts";
import {Button} from "@/components/ui/button.tsx";

export const CLASS_LOCATION_KIND = {
    ALL: 'All',
    MAVEN_JAR: 'Maven JAR',
    JAR: 'JAR',
    ZIP: 'ZIP',
    MAIN_CLASS_PACKAGE: 'Main-class package',
    JAVA_PLATFORM: 'Java platform',
    JDK_INTERNAL: 'JDK internal',
    OTHER: 'Other'
} as const;

type ListSearchInput = {
    label: string;
    value: string;
    onValueChange: (value: string) => void;
    placeholder: string;
}

type FilterChipProps = {
    label: string;
    count: number;
    pressed: boolean;
    onClick: () => void;
    accentClassName?: string;
};

type ClassLocationKind = Exclude<(typeof CLASS_LOCATION_KIND)[keyof typeof CLASS_LOCATION_KIND], typeof CLASS_LOCATION_KIND.ALL>;
type ClassLocationFilter = (typeof CLASS_LOCATION_KIND)[keyof typeof CLASS_LOCATION_KIND];

const CLASS_LOCATION_KINDS: ClassLocationKind[] = [
    CLASS_LOCATION_KIND.MAVEN_JAR,
    CLASS_LOCATION_KIND.JAR,
    CLASS_LOCATION_KIND.ZIP,
    CLASS_LOCATION_KIND.MAIN_CLASS_PACKAGE,
    CLASS_LOCATION_KIND.JAVA_PLATFORM,
    CLASS_LOCATION_KIND.JDK_INTERNAL,
    CLASS_LOCATION_KIND.OTHER,
];

const kindBadgeStyles: Record<ClassLocationKind, string> = {
    [CLASS_LOCATION_KIND.MAVEN_JAR]: 'border border-[#005a87] bg-[#006da3] text-white hover:bg-[#005a87]! hover:text-white!',
    [CLASS_LOCATION_KIND.JAR]: 'border border-[#be6f00] bg-[#ed8b00] text-white hover:bg-[#be6f00]! hover:text-white!',
    [CLASS_LOCATION_KIND.ZIP]: 'border border-border bg-background text-muted-foreground',
    [CLASS_LOCATION_KIND.MAIN_CLASS_PACKAGE]: 'bg-success/10 text-success',
    [CLASS_LOCATION_KIND.JAVA_PLATFORM]: 'border border-[#005c78] bg-[#007396] text-white hover:bg-[#005c78]! hover:text-white!',
    [CLASS_LOCATION_KIND.JDK_INTERNAL]: 'border border-[#be6f00] bg-[#ed8b00] text-white hover:bg-[#be6f00]! hover:text-white!',
    [CLASS_LOCATION_KIND.OTHER]: 'bg-primary/10 text-primary',
};

type ClassLocationsExplorerProps = {
    title: string;
    applicationPackage: string | null;
    locations: string[];
};

type KindOption = {
    value: ClassLocationFilter;
    label: string;
    count: number;
};

export function ClassLocationsExplorer({title, locations, applicationPackage}: ClassLocationsExplorerProps) {
    const [selectedKind, setSelectedKind] = useState<ClassLocationFilter>(CLASS_LOCATION_KIND.ALL);
    const [query, setQuery] = useState('');

    const kindOptions = useMemo((): KindOption[] => {
        const counts = new Map<ClassLocationKind, number>();
        for (const location of locations) {
            const kind = getClassLocationKind(location, applicationPackage);
            counts.set(kind, (counts.get(kind) ?? 0) + 1);
        }
        return [
            {value: CLASS_LOCATION_KIND.ALL, label: CLASS_LOCATION_KIND.ALL, count: locations.length},
            ...CLASS_LOCATION_KINDS
                .filter(kind => (counts.get(kind) ?? 0) > 0)
                .map(kind => ({value: kind, label: kind, count: counts.get(kind) ?? 0})),
        ];
    }, [locations, applicationPackage]);

    const activeKind = kindOptions.some(option => option.value === selectedKind)
        ? selectedKind
        : CLASS_LOCATION_KIND.ALL;

    const filteredLocations = useMemo(() => {
        const normalizedQuery = query.trim().toLowerCase();

        return locations.filter(location => {
            if (
                activeKind !== CLASS_LOCATION_KIND.ALL &&
                getClassLocationKind(location, applicationPackage) !== activeKind
            ) {
                return false;
            }

            return !normalizedQuery || location.toLowerCase().includes(normalizedQuery);
        });
    }, [locations, query, activeKind, applicationPackage]);

    const showKindFilters = kindOptions.length > 2;
    const showSearch = locations.length > 12;

    if (locations.length === 0) {
        return (
            <div className="min-w-0">
                <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                    {title} (0)
                </h4>
                <p className="mt-2 rounded-lg bg-muted/40 p-3 text-xs leading-relaxed text-muted-foreground">
                    List is empty!
                </p>
            </div>
        );
    }

    return (
        <div className="min-w-0">
            <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                {title} ({locations.length})
            </h4>

            {(showKindFilters || showSearch) && (
                <div className="mt-2 flex flex-col gap-2">
                    {showKindFilters && (
                        <div role="group" className="flex flex-wrap gap-1">
                            {kindOptions.map(option => (
                                <FilterChip
                                    key={option.value}
                                    label={option.label}
                                    count={option.count}
                                    pressed={activeKind === option.value}
                                    accentClassName={option.value === CLASS_LOCATION_KIND.ALL ? undefined : kindBadgeStyles[option.value]}
                                    onClick={() => setSelectedKind(option.value)}
                                />
                            ))}
                        </div>
                    )}
                    {showSearch && (
                        <ListSearchInput
                            label="Filter class locations"
                            value={query}
                            onValueChange={setQuery}
                            placeholder="Filter class locations..."
                        />
                    )}
                </div>
            )}

            {filteredLocations.length > 0 ? (
                <>
                    <div className="mt-2 flex items-center justify-between rounded-t-lg bg-muted px-2.5 py-1.5
                        font-mono text-[11px] tracking-wider text-muted-foreground uppercase">
                        <span>Artifact / parent</span>
                        <span>Type</span>
                    </div>
                    <ScrollArea className="rounded-b-lg bg-muted/60 **:data-[slot=scroll-area-viewport]:max-h-80">
                        <ul className="flex flex-col gap-0.5 p-1.5 pt-0.5 font-mono text-xs text-muted-foreground">
                            {filteredLocations.map((location, index) => {
                                const {name, folder} = parseClassLocationPath(location);
                                const kind = getClassLocationKind(location, applicationPackage);
                                return (
                                    <li key={`${index}-${location}`}
                                        className="rounded-md px-2 py-1 leading-relaxed break-all hover:bg-accent">
                                        <span className="flex items-start justify-between gap-2">
                                            <span className="min-w-0">
                                                <span className="block font-medium break-all text-foreground">
                                                    {name || location}
                                                </span>
                                                {folder && (
                                                    <span className="block break-all text-foreground/70">{folder}</span>
                                                )}
                                            </span>
                                            <TintedBadge className={kindBadgeStyles[kind]}>{kind}</TintedBadge>
                                        </span>
                                    </li>
                                );
                            })}
                        </ul>
                    </ScrollArea>
                </>
            ) : (
                <p role="status" className="mt-2 rounded-lg bg-muted/40 p-3 text-xs text-muted-foreground">
                    No entries match your filter.
                </p>
            )}
        </div>
    );
}

function TintedBadge({className, children}: { className: string; children: ReactNode }) {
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

function ListSearchInput({label, value, onValueChange, placeholder}: ListSearchInput) {
    return (
        <div className="relative">
            <Search
                aria-hidden="true"
                size={16}
                className="pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-muted-foreground"
            />
            <Input
                type="search"
                aria-label={label}
                value={value}
                onChange={(event) => onValueChange(event.target.value)}
                placeholder={placeholder}
                className="h-9 border-transparent bg-muted/50 pl-8"
            />
        </div>
    );
}

function FilterChip({label, count, pressed, onClick, accentClassName}: FilterChipProps) {
    const tinted = Boolean(accentClassName);

    return (
        <Button
            type="button"
            variant={tinted ? 'ghost' : pressed ? 'secondary' : 'ghost'}
            size="sm"
            onClick={onClick}
            className={cn(
                'h-7 px-2 text-xs',
                tinted && accentClassName,
                tinted && pressed && 'ring-1 ring-inset ring-current/40',
            )}
        >
            {label}
            <span className={cn('tabular-nums', tinted ? 'opacity-70' : 'text-muted-foreground')}>
                {formatNumber(count)}
            </span>
        </Button>
    );
}

function getClassLocationKind(location: string, applicationPackage: string | null): ClassLocationKind {
    const normalized = location.replaceAll("\\", "/").toLowerCase();

    if (normalized.endsWith(".jar")) {
        return normalized.includes("/.m2/repository/") ? CLASS_LOCATION_KIND.MAVEN_JAR : CLASS_LOCATION_KIND.JAR;
    }
    if (normalized.endsWith(".zip")) {
        return CLASS_LOCATION_KIND.ZIP;
    }
    if (applicationPackage && (location === applicationPackage || location.startsWith(`${applicationPackage}.`))) {
        return CLASS_LOCATION_KIND.MAIN_CLASS_PACKAGE;
    }
    if (location.startsWith("java.")) {
        return CLASS_LOCATION_KIND.JAVA_PLATFORM;
    }
    if (location.startsWith("jdk.") || location.startsWith("sun.") || location.startsWith("com.sun.")) {
        return CLASS_LOCATION_KIND.JDK_INTERNAL;
    }
    return CLASS_LOCATION_KIND.OTHER;
}

function parseClassLocationPath(location: string): { name: string; folder: string | null } {
    const trimmed = location.replace(/[\\/]+$/, '');
    const separatorIndex = Math.max(trimmed.lastIndexOf('\\'), trimmed.lastIndexOf('/'));
    return {
        name: separatorIndex >= 0 ? trimmed.slice(separatorIndex + 1) : trimmed,
        folder: separatorIndex > 0 ? trimmed.slice(0, separatorIndex) : null,
    };
}