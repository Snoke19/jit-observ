import {ChevronRightIcon} from 'lucide-react';
import type {CompilationTagInfo} from '@/lib/api/types.ts';
import {methodSignatureClass} from '@/lib/colors/method-signature-colors.ts';
import {Button} from '@/components/ui/button';
import {Collapsible, CollapsibleContent, CollapsibleTrigger,} from '@/components/ui/collapsible';
import {cn} from 'cn';

export type TagHover = {
    isHovered: (label: string) => boolean;
    isDimmed: (label: string) => boolean;
    onHoverLabel: (label: string | null) => void;
};

type TagNodeProps = {
    tag: CompilationTagInfo;
    depth: number;
    hover?: TagHover;
};

export function TagNode({tag, depth, hover}: TagNodeProps) {
    const hasChildren = tag.children.length > 0;

    if (!hasChildren) {
        return <TagLeafRow tag={tag} hover={hover}/>;
    }

    return (
        <Collapsible defaultOpen={depth === 0}>
            <CollapsibleTrigger
                render={
                    <Button variant="ghost" size="sm">
                        <ChevronRightIcon
                            className="size-3.5 shrink-0 text-muted-foreground transition-transform group-data-panel-open/button:rotate-90"/>
                        <TagLabel tag={tag} selfClosing={false} hover={hover}/>
                    </Button>
                }
            />
            <CollapsibleContent>
                <div className="ml-4 flex flex-col border-l border-border/40 pl-2">
                    {tag.children.map((child, i) => (
                        <TagNode key={`${child.tagName}-${i}`} tag={child} depth={depth + 1} hover={hover}/>
                    ))}
                </div>
            </CollapsibleContent>
        </Collapsible>
    );
}

function TagLeafRow({tag, hover}: { tag: CompilationTagInfo; hover?: TagHover }) {
    return (
        <div
            className="flex w-full items-center gap-1.5 rounded-md py-1 pl-5.5 pr-2 font-mono text-xs hover:bg-muted/50">
            <TagLabel tag={tag} selfClosing hover={hover}/>
        </div>
    );
}

type TagLabel = {
    tag: CompilationTagInfo;
    selfClosing: boolean;
    hover?: TagHover;
}

function TagLabel({tag, selfClosing, hover}: TagLabel) {
    const attrs = Object.entries(tag.attributes);

    return (
        <span className="flex min-w-0 flex-1 flex-wrap items-baseline gap-x-1.5 gap-y-0.5 text-left">
            <span className={methodSignatureClass('punctuation')}>&lt;</span>
            <span className={methodSignatureClass('type')}>{tag.tagName}</span>
            {attrs.map(([key, value]) => {
                const isHovered = hover?.isHovered(key) ?? false;
                const isDimmed = hover?.isDimmed(key) ?? false;
                return (
                    <span
                        key={key}
                        onMouseEnter={() => hover?.onHoverLabel(key)}
                        onMouseLeave={() => hover?.onHoverLabel(null)}
                        className={cn(
                            'flex items-baseline gap-0.5 rounded-sm px-0.5 transition-colors',
                            isDimmed && 'opacity-40',
                            isHovered && 'bg-primary/10 ring-1 ring-inset ring-primary/30',
                        )}
                    >
                        <span>
                            <span className={methodSignatureClass('class')}>{key}</span>
                            <span className={methodSignatureClass('punctuation')}>=</span>
                        </span>
                        <span className="text-foreground" title={decodeEntities(value)}>
                            <span className={methodSignatureClass('punctuation')}>&quot;</span>
                            {decodeEntities(value)}
                            <span className={methodSignatureClass('punctuation')}>&quot;</span>
                        </span>
                    </span>
                );
            })}
            <span className={methodSignatureClass('punctuation')}>{selfClosing ? '/>' : '>'}</span>
        </span>
    );
}

export function decodeEntities(value: string): string {
    return value
        .replace(/&lt;/g, '<')
        .replace(/&gt;/g, '>')
        .replace(/&quot;/g, '"')
        .replace(/&apos;/g, "'")
        .replace(/&#(\d+);/g, (_, code: string) => String.fromCharCode(Number(code)))
        .replace(/&amp;/g, '&');
}