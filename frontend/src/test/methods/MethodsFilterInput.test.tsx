import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {MethodsFilterInput} from '@/features/workbench/methods/components/MethodsFilterInput.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

const PACKAGES: PackageOption[] = [
    {name: 'com.observe', count: 3},
    {name: 'com.observe.demo', count: 2},
    {name: 'com.observer', count: 1},
    {name: 'java.util.concurrent', count: 5},
];

type RenderProps = {
    query?: string;
    selected?: string[];
    packages?: PackageOption[];
    countVisible?: number;
    onSelect?: (token: string) => void;
    onRemove?: (token: string) => void;
    onClear?: () => void;
};

/**
 * The query is controlled by the parent (it drives the table search), so the
 * harness keeps it in a variable and rerenders on every change — the same flow
 * MethodsSection runs with useMethodsQuery.
 */
function renderInput({
                         query = '',
                         selected = [],
                         packages = PACKAGES,
                         countVisible = 4,
                         onSelect,
                         onRemove,
                         onClear,
                     }: RenderProps = {}) {
    const handles = {
        handleQueryChange: vi.fn(),
        handleSelect: onSelect ?? vi.fn(),
        handleRemove: onRemove ?? vi.fn(),
        handleClear: onClear ?? vi.fn(),
    };
    let currentQuery = query;

    function Harness() {
        return (
            <MethodsFilterInput
                query={currentQuery}
                onQueryChange={value => {
                    currentQuery = value;
                    handles.handleQueryChange(value);
                }}
                packages={packages}
                selected={selected}
                onSelect={handles.handleSelect}
                onRemove={handles.handleRemove}
                onClear={handles.handleClear}
                countVisible={countVisible}
                countTotal={4}
            />
        );
    }

    const view = render(<Harness/>);
    return {...handles, rerender: () => view.rerender(<Harness/>)};
}

function filterInput() {
    return screen.getByRole('combobox', {name: 'Search and filter by package'}) as HTMLInputElement;
}

function typeIntoInput(value: string, rerender: () => void) {
    const input = filterInput();
    input.focus();
    fireEvent.change(input, {target: {value}});
    rerender();
    return input;
}

afterEach(() => {
    cleanup();
});

describe('MethodsFilterInput', () => {
    it('renders removable chips and a clear action for the selected tokens', () => {
        const {handleRemove, handleClear} = renderInput({selected: ['com.observe', 'java.util.concurrent']});

        expect(screen.getByText('com.observe')).not.toBeNull();
        expect(screen.getByText('java.util.concurrent')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Remove package com.observe'}));
        expect(handleRemove).toHaveBeenCalledWith('com.observe');

        fireEvent.click(screen.getByRole('button', {name: 'Clear filters'}));
        expect(handleClear).toHaveBeenCalledTimes(1);
    });

    it('exposes the combobox, chip remove and clear actions with accessible names', () => {
        const {rerender} = renderInput({selected: ['com.observe']});

        const input = filterInput();
        expect(input.getAttribute('aria-label')).toBe('Search and filter by package');
        expect(screen.getByRole('button', {name: 'Remove package com.observe'})).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Clear filters'})).not.toBeNull();
        expect(input.getAttribute('aria-expanded')).toBe('false');
        expect(input.getAttribute('aria-activedescendant')).toBeNull();

        typeIntoInput('com.obs', rerender);
        fireEvent.keyDown(filterInput(), {key: 'ArrowDown'});
        const openInput = filterInput();
        expect(openInput.getAttribute('aria-expanded')).toBe('true');
        expect(openInput.getAttribute('aria-controls')).toBe(screen.getByRole('listbox').id);
        expect(openInput.getAttribute('aria-activedescendant')).toBe(screen.getAllByRole('option')[0].id);
    });

    it('renders the chosen packages at the start of the field, before the search word', () => {
        renderInput({selected: ['com.observe']});

        const input = filterInput();
        const chip = input.previousElementSibling;
        expect(chip?.getAttribute('data-slot')).toBe('badge');
    });

    it('hides the clear action while the field is empty', () => {
        renderInput();
        expect(screen.queryByRole('button', {name: 'Clear filters'})).toBeNull();
    });

    it('shows the clear action for a word alone or chips alone', () => {
        renderInput({query: 'alpha'});
        expect(screen.getByRole('button', {name: 'Clear filters'})).not.toBeNull();

        cleanup();
        renderInput({selected: ['com.observe']});
        expect(screen.getByRole('button', {name: 'Clear filters'})).not.toBeNull();
    });

    it('empties the word and the chips with one clear action', () => {
        const {handleQueryChange, handleClear} = renderInput({query: 'alpha', selected: ['com.observe']});

        // The clear intent goes to the parent alone; it rewrites both URL params.
        fireEvent.click(screen.getByRole('button', {name: 'Clear filters'}));
        expect(handleClear).toHaveBeenCalledTimes(1);
        expect(handleQueryChange).not.toHaveBeenCalled();
    });

    it('shows the filtered-of-total count in the field', () => {
        renderInput({countVisible: 1});

        const group = filterInput().closest('[data-slot=input-group]');
        if (!group) throw new Error('filter input group not found');
        const addons = group.querySelectorAll('[data-slot=input-group-addon]');
        expect(addons[addons.length - 1]?.textContent).toBe('1 / 4');
    });

    it('opens the dropdown while typing and filters it by the typed word', () => {
        const {rerender} = renderInput();

        typeIntoInput('com.obs', rerender);
        expect(screen.getByRole('listbox')).not.toBeNull();
        // Option text is "<name><count>"; the word narrows the list by prefix.
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['com.observe3', 'com.observe.demo2', 'com.observer1']);
        expect(screen.queryByText('java.util.concurrent')).toBeNull();
    });

    it('never suggests an already-selected package', () => {
        const {rerender} = renderInput({selected: ['com.observe']});
        typeIntoInput('com', rerender);
        // The selected com.observe (count 3) must be absent.
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['com.observe.demo2', 'com.observer1']);
    });

    it('keeps the dropdown closed while typing a word that matches no package', () => {
        const {rerender} = renderInput();

        typeIntoInput('alphaWorker', rerender);
        expect(screen.queryByRole('listbox')).toBeNull();
        // The word stays in the field as the search text.
        expect(filterInput().value).toBe('alphaWorker');
    });

    it('shows no dropdown when every package is already selected', () => {
        renderInput({selected: PACKAGES.map(option => option.name)});

        fireEvent.click(filterInput());
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('shows no dropdown when the session has no packages', () => {
        renderInput({packages: []});

        fireEvent.click(filterInput());
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('selects the highlighted suggestion with Arrow keys and Enter', () => {
        const {handleSelect, handleQueryChange, rerender} = renderInput();

        const input = typeIntoInput('com.observe', rerender);
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(input.getAttribute('aria-activedescendant')).toBe(
            screen.getAllByRole('option')[1].id,
        );
        fireEvent.keyDown(input, {key: 'Enter'});

        // Consuming the word is the parent's job: the field only reports the choice
        // (the one onQueryChange call is the typing echo).
        expect(handleSelect).toHaveBeenCalledWith('com.observe.demo');
        expect(handleQueryChange).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('selects an exact package match on Enter without a highlighted suggestion', () => {
        const {handleSelect, handleQueryChange, rerender} = renderInput();

        const input = typeIntoInput('com.observe', rerender);
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).toHaveBeenCalledWith('com.observe');
        expect(handleQueryChange).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('leaves a word that matches no package as the search text on Enter', () => {
        const {handleSelect, rerender} = renderInput();

        const input = typeIntoInput('no.such', rerender);
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).not.toHaveBeenCalled();
        expect(screen.queryByRole('listbox')).toBeNull();
        expect(input.value).toBe('no.such');
    });

    it('leaves a partial prefix as the search text on Enter', () => {
        const {handleSelect, rerender} = renderInput();

        const input = typeIntoInput('com.obs', rerender);
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).not.toHaveBeenCalled();
        expect(input.value).toBe('com.obs');
    });

    it('ignores empty and whitespace-only input on Enter', () => {
        const {handleSelect, rerender} = renderInput();

        const input = typeIntoInput('   ', rerender);
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).not.toHaveBeenCalled();
        expect(input).not.toBeNull();
    });

    it('closes the listbox on Escape', () => {
        renderInput();

        fireEvent.click(filterInput());
        expect(screen.getByRole('listbox')).not.toBeNull();

        fireEvent.keyDown(filterInput(), {key: 'Escape'});

        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('closes the listbox when a click lands outside the component', () => {
        renderInput();

        fireEvent.click(filterInput());
        expect(screen.getByRole('listbox')).not.toBeNull();

        // Base UI dismisses on the outside click that follows an outside press.
        fireEvent.pointerDown(document.body);
        fireEvent.click(document.body);
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('selects a suggestion with a click and closes the listbox', () => {
        const {handleSelect, handleQueryChange} = renderInput();

        fireEvent.click(filterInput());
        // Accessible option names are "<name><count>"; select the com.observe (count 3) suggestion.
        const option = screen.getByRole('option', {name: 'com.observe3'});
        // A real mouse click focuses the option before the click handler runs.
        option.focus();
        fireEvent.click(option);

        // The parent consumes the word; the field only reports the choice.
        expect(handleSelect).toHaveBeenCalledWith('com.observe');
        expect(handleQueryChange).not.toHaveBeenCalled();
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('opens the suggestions when the input is clicked', () => {
        renderInput();

        fireEvent.click(filterInput());

        expect(screen.getByRole('listbox')).not.toBeNull();
    });

    it('wraps keyboard navigation at both ends of the suggestion list', () => {
        renderInput();

        fireEvent.click(filterInput());
        const input = filterInput();
        const options = screen.getAllByRole('option');

        fireEvent.keyDown(input, {key: 'ArrowUp'});
        expect(input.getAttribute('aria-activedescendant')).toBe(options[options.length - 1].id);

        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(input.getAttribute('aria-activedescendant')).toBe(options[0].id);
    });

    it('removes the last selected package on Backspace in an empty field', () => {
        const {handleRemove} = renderInput({selected: ['com.observe', 'java.util.concurrent']});

        const input = filterInput();
        input.focus();
        fireEvent.keyDown(input, {key: 'Backspace'});

        expect(handleRemove).toHaveBeenCalledWith('java.util.concurrent');
    });

    it('keeps the chips while a search word is typed (Backspace edits the word)', () => {
        const {handleRemove, rerender} = renderInput({selected: ['com.observe']});

        const input = typeIntoInput('ali', rerender);
        fireEvent.keyDown(input, {key: 'Backspace'});

        expect(handleRemove).not.toHaveBeenCalled();
    });
});
