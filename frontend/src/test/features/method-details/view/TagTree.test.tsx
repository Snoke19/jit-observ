import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {type TagHover, TagNode} from '@/features/workbench/method-details/view/TagTree.tsx';
import type {CompilationTagInfo} from '@/lib/api/types.ts';

afterEach(cleanup);

function tag(
    tagName: string,
    attributes: Record<string, string> = {},
    children: CompilationTagInfo[] = [],
): CompilationTagInfo {
    return {tagName, attributes, children};
}

function attributeRow(name: string): HTMLElement {
    const row = screen.getByText(name).parentElement?.parentElement;
    if (!row) throw new Error(`Missing attribute row for ${name}`);
    return row;
}

describe('TagNode XML syntax highlighting', () => {
    it('renders every syntax role with consistent typography and decoded values', () => {
        const longValue = 'long'.repeat(60);
        const {container} = render(
            <TagNode
                depth={0}
                tag={tag(
                    'task',
                    {
                        compile_id: '1',
                        stamp: '0.155',
                        success: 'true',
                        failed: 'false',
                        method: 'java.lang.Object &lt;init&gt; ()V',
                        empty: '',
                        long: longValue,
                    },
                    [tag('phase', {name: 'code_cache', numeric_entity: '&#52;&#50;'})],
                )}
            />,
        );

        expect(screen.getByText('task').className).toBe('text-sig-type');
        expect(screen.getByText('phase').className).toBe('text-sig-type');
        expect(screen.getByText('compile_id').className).toBe('text-xml-attribute');
        expect(screen.getByText('1').className).toBe('text-xml-number');
        expect(screen.getByText('0.155').className).toBe('text-xml-number');
        expect(screen.getByText('true').className).toBe('text-xml-boolean');
        expect(screen.getByText('false').className).toBe('text-xml-boolean');
        expect(screen.getByText('java.lang.Object <init> ()V').className).toBe('text-xml-string');
        expect(screen.getByText('code_cache').className).toBe('text-xml-string');
        expect(screen.getByText('code_cache').parentElement?.getAttribute('title')).toBe('code_cache');
        expect(screen.getByText('42').className).toBe('text-xml-number');
        expect(screen.getByText(longValue).className).toBe('text-xml-string');
        expect(screen.getByText(longValue).parentElement?.getAttribute('title')).toBe(longValue);

        for (const open of screen.getAllByText('<')) {
            expect(open.className).toBe('text-sig-punctuation');
        }
        expect(screen.getByText('>').className).toBe('text-sig-punctuation');
        expect(screen.getByText('/>').className).toBe('text-sig-punctuation');
        for (const equal of screen.getAllByText('=')) {
            expect(equal.className).toBe('text-sig-punctuation');
        }
        for (const quote of screen.getAllByText('"')) {
            expect(quote.className).toBe('text-sig-punctuation');
        }

        const empty = container.querySelector('[title=""]');
        expect(empty?.querySelector('.text-xml-string')).not.toBeNull();

        for (const name of ['task', 'phase']) {
            expect(screen.getByText(name).parentElement?.className).toContain('font-mono text-xs font-normal');
        }
    });

    it('keeps hover and dimming behavior while rendering separate value roles', () => {
        const onHoverLabel = vi.fn();
        const hover: TagHover = {
            isHovered: label => label === 'compile_id',
            isDimmed: label => label === 'stamp',
            onHoverLabel,
        };
        render(<TagNode depth={0} tag={tag('task', {compile_id: '1', stamp: '0.2'})} hover={hover}/>);

        const hovered = attributeRow('compile_id');
        const dimmed = attributeRow('stamp');
        expect(hovered.className).toContain('bg-primary/10');
        expect(hovered.className).toContain('ring-primary/30');
        expect(hovered.className).not.toContain('opacity-40');
        expect(dimmed.className).toContain('opacity-40');
        expect(dimmed.className).not.toContain('bg-primary/10');
        expect(screen.getByText('1').className).toBe('text-xml-number');
        expect(screen.getByText('0.2').className).toBe('text-xml-number');

        fireEvent.mouseEnter(hovered);
        expect(onHoverLabel).toHaveBeenLastCalledWith('compile_id');
        fireEvent.mouseLeave(hovered);
        expect(onHoverLabel).toHaveBeenLastCalledWith(null);
    });
});
