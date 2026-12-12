import {useRef} from 'react';
import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {PackageSuggestionsPopover} from '@/features/workbench/methods/components/PackageSuggestionsPopover.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

const OPTIONS: PackageOption[] = [
    {name: 'java.lang', count: 1200},
    {name: 'java.util', count: 42},
    {name: 'com.demo.app', count: 7},
];

type HarnessProps = {
    open?: boolean;
    onOpenChange?: (open: boolean) => void;
    loading?: boolean;
    matches?: readonly PackageOption[];
    visible?: readonly PackageOption[];
    listBoxId?: string;
    highlightIndex?: number;
    onSelect?: (name: string) => void;
};

function PopoverHarness({
                            open = true,
                            onOpenChange = vi.fn(),
                            loading = false,
                            matches = OPTIONS,
                            visible = OPTIONS,
                            listBoxId = 'pkg-listbox',
                            highlightIndex = -1,
                            onSelect = vi.fn(),
                        }: HarnessProps) {
    const anchorRef = useRef<HTMLDivElement>(null);
    return (
        <div>
            <div ref={anchorRef}>anchor</div>
            <PackageSuggestionsPopover
                anchorRef={anchorRef}
                open={open}
                onOpenChange={onOpenChange}
                loading={loading}
                matches={matches}
                visible={visible}
                listBoxId={listBoxId}
                highlightIndex={highlightIndex}
                onSelect={onSelect}
            />
        </div>
    );
}

describe('PackageSuggestionsPopover', () => {
    afterEach(cleanup);

    it('renders nothing in the popover when closed', () => {
        render(<PopoverHarness open={false}/>);

        expect(screen.queryByText('Packages')).toBeNull();
    });

    it('renders header count, formatted options, and keyboard hints when open', () => {
        render(<PopoverHarness/>);

        expect(screen.getByText('Packages')).not.toBeNull();
        expect(screen.getByText('3 matching')).not.toBeNull();

        expect(screen.getByTitle('java.lang').textContent).toBe('java.lang');
        expect(document.getElementById('pkg-listbox-option-0')!.textContent).toContain((1200).toLocaleString());
        expect(screen.getByTitle('java.util').textContent).toBe('java.util');
        expect(screen.getByText('42')).not.toBeNull();

        expect(screen.getByText('↑')).not.toBeNull();
        expect(screen.getByText('↓')).not.toBeNull();
        expect(screen.getByText('Enter')).not.toBeNull();
        expect(screen.getByText('Esc')).not.toBeNull();
    });

    it('shows loading message only when loading and matches is empty', () => {
        const {rerender} = render(<PopoverHarness loading={true} matches={[]} visible={[]}/>);
        expect(screen.getByText('Loading packages…')).not.toBeNull();
        expect(screen.getByText('0 matching')).not.toBeNull();

        rerender(<PopoverHarness loading={true} matches={OPTIONS} visible={OPTIONS}/>);
        expect(screen.queryByText('Loading packages…')).toBeNull();
    });

    it('highlights the option at highlightIndex', () => {
        render(<PopoverHarness highlightIndex={1}/>);

        const firstOption = document.getElementById('pkg-listbox-option-0')!;
        const secondOption = document.getElementById('pkg-listbox-option-1')!;
        const thirdOption = document.getElementById('pkg-listbox-option-2')!;

        expect(screen.getByRole('listbox')).not.toBeNull();
        expect(screen.getByRole('option', {name: /java\.util/}).getAttribute('aria-selected')).toBe('true');
        expect(screen.getByRole('option', {name: /java\.lang/}).getAttribute('aria-selected')).toBe('false');
        expect(firstOption.className.split(' ')).not.toContain('bg-accent');
        expect(secondOption.className.split(' ')).toContain('bg-accent');
        expect(secondOption.className.split(' ')).toContain('text-accent-foreground');
        expect(thirdOption.className.split(' ')).not.toContain('bg-accent');
    });

    it('calls onSelect when clicking an option and prevents default on mouseDown', () => {
        const onSelect = vi.fn();
        render(<PopoverHarness onSelect={onSelect}/>);

        const option = document.getElementById('pkg-listbox-option-2')!;
        const mouseDownEvent = new MouseEvent('mousedown', {bubbles: true, cancelable: true});
        option.dispatchEvent(mouseDownEvent);
        expect(mouseDownEvent.defaultPrevented).toBe(true);

        fireEvent.click(option);
        expect(onSelect).toHaveBeenCalledTimes(1);
        expect(onSelect).toHaveBeenCalledWith('com.demo.app');
    });
});
