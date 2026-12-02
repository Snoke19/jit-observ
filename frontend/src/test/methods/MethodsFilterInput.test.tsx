import {act, cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {MethodsFilterInput} from '@/features/workbench/methods/components/MethodsFilterInput.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

const PACKAGES: PackageOption[] = [
    {name: 'com.demo.alpha', count: 12},
    {name: 'com.demo.beta', count: 8},
    {name: 'java.lang', count: 50},
    {name: 'java.util', count: 25},
];

type RenderProps = {
    appliedQuery?: string;
    onApplyQuery?: (value: string) => void;
    packages?: readonly PackageOption[];
    packagesLoading?: boolean;
    selected?: readonly string[];
    onSelect?: (token: string) => void;
    onRemove?: (token: string) => void;
    onClear?: () => void;
    countVisible?: number;
};

function renderInput({
                         appliedQuery = '',
                         onApplyQuery = vi.fn(),
                         packages = PACKAGES,
                         packagesLoading = false,
                         selected = [],
                         onSelect = vi.fn(),
                         onRemove = vi.fn(),
                         onClear = vi.fn(),
                         countVisible = 42,
                     }: RenderProps = {}) {
    return render(
        <MethodsFilterInput
            appliedQuery={appliedQuery}
            onApplyQuery={onApplyQuery}
            packages={packages}
            packagesLoading={packagesLoading}
            selected={selected}
            onSelect={onSelect}
            onRemove={onRemove}
            onClear={onClear}
            countVisible={countVisible}
        />,
    );
}

function getInput(): HTMLInputElement {
    return screen.getByPlaceholderText('Search or filter by package...') as HTMLInputElement;
}

describe('MethodsFilterInput', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        cleanup();
        vi.useRealTimers();
    });

    it('renders input, visible count, and selected package badges', () => {
        renderInput({
            appliedQuery: 'compute',
            selected: ['com.demo.alpha', 'java.lang'],
            countVisible: 17,
        });

        expect(getInput().value).toBe('compute');
        expect(screen.getByText('17')).not.toBeNull();
        expect(screen.getByTitle('com.demo.alpha')).not.toBeNull();
        expect(screen.getByTitle('java.lang')).not.toBeNull();
        expect(screen.getByTitle('Remove package com.demo.alpha')).not.toBeNull();
        expect(screen.getByTitle('Remove package java.lang')).not.toBeNull();
    });

    it('debounces onApplyQuery by 300ms when typing', () => {
        const onApplyQuery = vi.fn();
        renderInput({onApplyQuery});

        fireEvent.change(getInput(), {target: {value: 'worker'}});
        expect(getInput().value).toBe('worker');
        expect(onApplyQuery).not.toHaveBeenCalled();

        act(() => {
            vi.advanceTimersByTime(299);
        });
        expect(onApplyQuery).not.toHaveBeenCalled();

        act(() => {
            vi.advanceTimersByTime(1);
        });
        expect(onApplyQuery).toHaveBeenCalledTimes(1);
        expect(onApplyQuery).toHaveBeenCalledWith('worker');
    });

    it('shows clear button only when draft or selected is non-empty and clears on click', () => {
        const onClear = vi.fn();
        const {rerender} = renderInput({onClear});

        expect(screen.queryByTitle('Clear filters')).toBeNull();

        fireEvent.change(getInput(), {target: {value: 'abc'}});
        const clearButton = screen.getByTitle('Clear filters');
        fireEvent.click(clearButton);

        expect(onClear).toHaveBeenCalledTimes(1);
        expect(getInput().value).toBe('');
        expect(document.activeElement).toBe(getInput());

        rerender(
            <MethodsFilterInput
                appliedQuery=""
                onApplyQuery={vi.fn()}
                packages={PACKAGES}
                selected={['java.lang']}
                onSelect={vi.fn()}
                onRemove={vi.fn()}
                onClear={onClear}
                countVisible={5}
            />,
        );
        expect(screen.getByTitle('Clear filters')).not.toBeNull();
    });

    it('opens popover on click when matches exist or loading, and not when empty and idle', () => {
        const {rerender} = renderInput({packages: [], packagesLoading: false});
        fireEvent.click(getInput());
        expect(screen.queryByText('Packages')).toBeNull();

        rerender(
            <MethodsFilterInput
                appliedQuery=""
                onApplyQuery={vi.fn()}
                packages={PACKAGES}
                packagesLoading={false}
                selected={[]}
                onSelect={vi.fn()}
                onRemove={vi.fn()}
                onClear={vi.fn()}
                countVisible={10}
            />,
        );
        fireEvent.click(getInput());
        expect(screen.getByText('Packages')).not.toBeNull();
        expect(screen.getByText('4 matching')).not.toBeNull();
    });

    it('filters suggestions case-insensitively, excludes selected, and caps visible list at 50', () => {
        const manyPackages: PackageOption[] = Array.from({length: 55}, (_, i) => ({
            name: `com.pkg.item${String(i).padStart(2, '0')}`,
            count: i + 1,
        }));
        renderInput({
            packages: manyPackages,
            selected: ['com.pkg.item00', 'com.pkg.item01'],
        });

        fireEvent.change(getInput(), {target: {value: 'COM.PKG'}});

        expect(screen.getByText('53 matching')).not.toBeNull();
        const optionNames = Array.from(document.querySelectorAll('[id*="-option-"] > span:first-child'))
            .map(el => el.textContent);
        expect(optionNames).toHaveLength(50);
        expect(optionNames).not.toContain('com.pkg.item00');
        expect(optionNames).not.toContain('com.pkg.item01');
        expect(optionNames[0]).toBe('com.pkg.item02');
        expect(optionNames[49]).toBe('com.pkg.item51');
    });

    it('navigates suggestions with ArrowDown, ArrowUp, and closes on Escape', () => {
        renderInput();
        const input = getInput();

        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(screen.getByText('Packages')).not.toBeNull();
        expect(screen.getByTitle('com.demo.alpha').closest('div')!.className.split(' ')).toContain('bg-accent');

        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(screen.getByTitle('com.demo.beta').closest('div')!.className.split(' ')).toContain('bg-accent');

        fireEvent.keyDown(input, {key: 'ArrowUp'});
        expect(screen.getByTitle('com.demo.alpha').closest('div')!.className.split(' ')).toContain('bg-accent');

        fireEvent.keyDown(input, {key: 'Escape'});
        expect(screen.queryByText('Packages')).toBeNull();

        fireEvent.keyDown(input, {key: 'ArrowUp'});
        expect(screen.getByText('Packages')).not.toBeNull();
        expect(screen.getByTitle('java.util').closest('div')!.className.split(' ')).toContain('bg-accent');
    });

    it('selects highlighted suggestion on Enter, resets draft, and cancels pending query apply', () => {
        const onSelect = vi.fn();
        const onApplyQuery = vi.fn();
        renderInput({onSelect, onApplyQuery});
        const input = getInput();

        fireEvent.change(input, {target: {value: 'java'}});
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(onSelect).toHaveBeenCalledTimes(1);
        expect(onSelect).toHaveBeenCalledWith('java.util');
        expect(input.value).toBe('');
        expect(screen.queryByText('Packages')).toBeNull();

        act(() => {
            vi.advanceTimersByTime(500);
        });
        expect(onApplyQuery).not.toHaveBeenCalled();
    });

    it('selects exact package match or first suggestion on Enter, and applies raw query when no suggestions match', () => {
        const onSelect = vi.fn();
        const onApplyQuery = vi.fn();
        renderInput({onSelect, onApplyQuery});
        const input = getInput();

        fireEvent.change(input, {target: {value: 'java.lang'}});
        fireEvent.keyDown(input, {key: 'Enter'});
        expect(onSelect).toHaveBeenCalledWith('java.lang');

        onSelect.mockClear();
        fireEvent.change(input, {target: {value: 'beta'}});
        fireEvent.keyDown(input, {key: 'Enter'});
        expect(onSelect).toHaveBeenCalledWith('com.demo.beta');

        onSelect.mockClear();
        fireEvent.change(input, {target: {value: 'noSuchMethod'}});
        fireEvent.keyDown(input, {key: 'Enter'});
        expect(onSelect).not.toHaveBeenCalled();
        expect(onApplyQuery).toHaveBeenCalledWith('noSuchMethod');
    });

    it('closes popover without selecting when Enter is pressed for an already-selected exact package', () => {
        const onSelect = vi.fn();
        renderInput({selected: ['java.lang'], onSelect});
        const input = getInput();

        fireEvent.click(input);
        expect(screen.getByText('Packages')).not.toBeNull();

        fireEvent.change(input, {target: {value: 'java.lang'}});
        // No unselected matches, so reopen via loading=false/click won't open, test exact match path directly:
        fireEvent.keyDown(input, {key: 'Enter'});
        expect(onSelect).not.toHaveBeenCalled();
        expect(screen.queryByText('Packages')).toBeNull();
    });

    it('selects suggestion on click and removes tokens via badge button or Backspace on empty draft', () => {
        const onSelect = vi.fn();
        const onRemove = vi.fn();
        renderInput({selected: ['com.demo.alpha', 'java.lang'], onSelect, onRemove});
        const input = getInput();

        fireEvent.click(input);
        fireEvent.click(screen.getByTitle('com.demo.beta'));
        expect(onSelect).toHaveBeenCalledWith('com.demo.beta');
        expect(screen.queryByText('Packages')).toBeNull();

        fireEvent.click(screen.getByTitle('Remove package com.demo.alpha'));
        expect(onRemove).toHaveBeenCalledWith('com.demo.alpha');
        expect(document.activeElement).toBe(input);

        onRemove.mockClear();
        fireEvent.keyDown(input, {key: 'Backspace'});
        expect(onRemove).toHaveBeenCalledWith('java.lang');

        onRemove.mockClear();
        fireEvent.change(input, {target: {value: 'x'}});
        fireEvent.keyDown(input, {key: 'Backspace'});
        expect(onRemove).not.toHaveBeenCalled();
    });
});
