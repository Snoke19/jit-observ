import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {PackageTokenInput} from '@/features/workbench/methods/components/PackageTokenInput.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

const PACKAGES: PackageOption[] = [
    {name: 'com.observe', count: 3},
    {name: 'com.observe.demo', count: 2},
    {name: 'com.observer', count: 1},
    {name: 'java.util.concurrent', count: 5},
];

type RenderProps = {
    selected?: string[];
    onSelect?: (token: string) => void;
    onRemove?: (token: string) => void;
    onClear?: () => void;
};

function renderInput({selected = [], onSelect, onRemove, onClear}: RenderProps = {}) {
    const handleSelect = onSelect ?? vi.fn();
    const handleRemove = onRemove ?? vi.fn();
    const handleClear = onClear ?? vi.fn();
    render(
        <PackageTokenInput packages={PACKAGES} selected={selected}
                           onSelect={handleSelect} onRemove={handleRemove} onClear={handleClear}/>,
    );
    return {handleSelect, handleRemove, handleClear};
}

function typeIntoInput(value: string) {
    const input = screen.getByRole('combobox', {name: 'Filter by package'});
    input.focus();
    fireEvent.change(input, {target: {value}});
    return input;
}

afterEach(() => {
    cleanup();
});

describe('PackageTokenInput', () => {
    it('renders removable chips and a clear-all action for the selected tokens', () => {
        const {handleRemove, handleClear} = renderInput({selected: ['com.observe', 'java.util.concurrent']});

        expect(screen.getByText('com.observe')).not.toBeNull();
        expect(screen.getByText('java.util.concurrent')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Remove package com.observe'}));
        expect(handleRemove).toHaveBeenCalledWith('com.observe');

        fireEvent.click(screen.getByRole('button', {name: 'Clear all package filters'}));
        expect(handleClear).toHaveBeenCalledTimes(1);
    });

    it('hides the clear-all action when no tokens are selected', () => {
        renderInput();
        expect(screen.queryByRole('button', {name: 'Clear all package filters'})).toBeNull();
    });

    it('suggests packages from the available data as the user types', () => {
        renderInput();

        typeIntoInput('com.obs');
        const options = screen.getAllByRole('option');
        expect(options).toHaveLength(3);
        expect(options[0].textContent).toContain('com.observe');
        expect(options[0].textContent).toContain('3');
        expect(options[2].textContent).toContain('com.observer');
        expect(screen.queryByText('java.util.concurrent')).toBeNull();
    });

    it('never suggests an already-selected package', () => {
        renderInput({selected: ['com.observe']});
        typeIntoInput('com');
        // Option text is "<name><count>"; the selected com.observe (count 3) must be absent.
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['com.observe.demo2', 'com.observer1']);
    });

    it('shows an empty state when no package matches the typed text', () => {
        renderInput();
        typeIntoInput('no.such');
        expect(screen.getByText('No matching packages.')).not.toBeNull();
        expect(screen.queryByRole('option')).toBeNull();
    });

    it('selects the highlighted suggestion with Arrow keys and Enter', () => {
        const {handleSelect} = renderInput();

        const input = typeIntoInput('com.observe');
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(input.getAttribute('aria-activedescendant')).toBe(
            screen.getAllByRole('option')[1].id,
        );
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).toHaveBeenCalledWith('com.observe.demo');
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('adds the typed value on Enter when no suggestion is highlighted', () => {
        const {handleSelect} = renderInput();

        const input = typeIntoInput('com.observe');
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).toHaveBeenCalledWith('com.observe');
    });

    it('ignores empty and whitespace-only input on Enter', () => {
        const {handleSelect} = renderInput();

        const input = typeIntoInput('   ');
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).not.toHaveBeenCalled();
        expect(input).not.toBeNull();
    });

    it('closes the listbox on Escape', () => {
        renderInput();

        const input = typeIntoInput('com');
        fireEvent.keyDown(input, {key: 'Escape'});

        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('closes the listbox when a click lands outside the component', () => {
        renderInput();

        typeIntoInput('com');
        expect(screen.getByRole('listbox')).not.toBeNull();

        // Base UI dismisses on the outside click that follows an outside press.
        fireEvent.pointerDown(document.body);
        fireEvent.click(document.body);
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('selects a suggestion with a click and closes the listbox', () => {
        const {handleSelect} = renderInput();

        typeIntoInput('com');
        // Accessible option names are "<name><count>"; select the com.observe (count 3) suggestion.
        const option = screen.getByRole('option', {name: 'com.observe3'});
        // A real mouse click focuses the option before the click handler runs.
        option.focus();
        fireEvent.click(option);

        expect(handleSelect).toHaveBeenCalledWith('com.observe');
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('opens the suggestions when the input is clicked', () => {
        renderInput();

        fireEvent.click(screen.getByRole('combobox', {name: 'Filter by package'}));

        expect(screen.getByRole('listbox')).not.toBeNull();
    });

    it('wraps keyboard navigation at both ends of the suggestion list', () => {
        renderInput();

        const input = typeIntoInput('com');
        const options = screen.getAllByRole('option');

        fireEvent.keyDown(input, {key: 'ArrowUp'});
        expect(input.getAttribute('aria-activedescendant')).toBe(options[options.length - 1].id);

        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(input.getAttribute('aria-activedescendant')).toBe(options[0].id);
    });

    it('removes the last selected package on Backspace in an empty input', () => {
        const {handleRemove} = renderInput({selected: ['com.observe', 'java.util.concurrent']});

        const input = screen.getByRole('combobox', {name: 'Filter by package'});
        input.focus();
        fireEvent.keyDown(input, {key: 'Backspace'});

        expect(handleRemove).toHaveBeenCalledWith('java.util.concurrent');
    });
});
