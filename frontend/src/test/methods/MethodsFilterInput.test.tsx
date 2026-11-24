import {act, cleanup, fireEvent, render, screen} from '@testing-library/react';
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
    appliedQuery?: string;
    selected?: string[];
    packages?: PackageOption[];
    packagesLoading?: boolean;
    countVisible?: number;
    onSelect?: (token: string) => void;
    onRemove?: (token: string) => void;
    onClear?: () => void;
};

function renderInput({
                         appliedQuery = '',
                         selected = [],
                         packages = PACKAGES,
                         packagesLoading = false,
                         countVisible = 4,
                         onSelect,
                         onRemove,
                         onClear,
                     }: RenderProps = {}) {
    const handles = {
        handleApplyQuery: vi.fn(),
        handleSelect: onSelect ?? vi.fn(),
        handleRemove: onRemove ?? vi.fn(),
        handleClear: onClear ?? vi.fn(),
    };
    let currentQuery = appliedQuery;
    let currentPackagesLoading = packagesLoading;

    function Harness() {
        return (
            <MethodsFilterInput
                appliedQuery={currentQuery}
                onApplyQuery={value => {
                    currentQuery = value;
                    handles.handleApplyQuery(value);
                }}
                packages={packages}
                packagesLoading={currentPackagesLoading}
                selected={selected}
                onSelect={handles.handleSelect}
                onRemove={handles.handleRemove}
                onClear={handles.handleClear}
                countVisible={countVisible}
            />
        );
    }

    const view = render(<Harness/>);
    return {
        ...handles,
        unmount: () => view.unmount(),
        rerender: () => view.rerender(<Harness/>),
        // Simulates an external applied-query change (back/forward, clear-all).
        setAppliedQuery: (value: string) => {
            currentQuery = value;
            view.rerender(<Harness/>);
        },
        setPackagesLoading: (value: boolean) => {
            currentPackagesLoading = value;
            view.rerender(<Harness/>);
        },
    };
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

function manyPackages(count: number): PackageOption[] {
    return Array.from({length: count}, (_, index) => ({
        name: `pkg.${String(index).padStart(3, '0')}.app`,
        count: index + 1,
    }));
}

afterEach(() => {
    cleanup();
    vi.useRealTimers();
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
        renderInput({selected: ['com.observe']});

        const input = filterInput();
        expect(input.getAttribute('aria-label')).toBe('Search and filter by package');
        expect(input.getAttribute('aria-autocomplete')).toBe('list');
        expect(screen.getByRole('button', {name: 'Remove package com.observe'})).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Clear filters'})).not.toBeNull();
        expect(input.getAttribute('aria-expanded')).toBe('false');
        expect(input.getAttribute('aria-activedescendant')).toBeNull();

        typeIntoInput('com.obs', () => {
        });
        fireEvent.keyDown(filterInput(), {key: 'ArrowDown'});
        const openInput = filterInput();
        expect(openInput.getAttribute('aria-expanded')).toBe('true');
        expect(openInput.getAttribute('aria-controls')).toBe(screen.getByRole('listbox').id);
        expect(openInput.getAttribute('aria-activedescendant')).toBe(screen.getAllByRole('option')[0].id);
    });

    it('renders suggestions as semantic options rather than buttons', () => {
        renderInput();

        fireEvent.click(filterInput());

        const options = screen.getAllByRole('option');
        expect(options.length).toBeGreaterThan(0);
        for (const option of options) {
            expect(option.getAttribute('aria-selected')).not.toBeNull();
        }
    });

    it('marks the highlighted option with aria-selected', () => {
        renderInput();

        fireEvent.click(filterInput());
        expect(screen.getAllByRole('option')[0].getAttribute('aria-selected')).toBe('false');

        fireEvent.keyDown(filterInput(), {key: 'ArrowDown'});
        const options = screen.getAllByRole('option');
        expect(options[0].getAttribute('aria-selected')).toBe('true');
        expect(options[1].getAttribute('aria-selected')).toBe('false');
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

    it('returns focus to the field after removing a chip or clearing the filters', () => {
        const {handleRemove, handleClear} = renderInput({appliedQuery: 'alpha', selected: ['com.observe']});

        const remove = screen.getByRole('button', {name: 'Remove package com.observe'});
        remove.focus();
        fireEvent.click(remove);

        expect(handleRemove).toHaveBeenCalledWith('com.observe');
        expect(document.activeElement).toBe(filterInput());

        const clear = screen.getByRole('button', {name: 'Clear filters'});
        clear.focus();
        fireEvent.click(clear);

        expect(handleClear).toHaveBeenCalledTimes(1);
        expect(document.activeElement).toBe(filterInput());
    });

    it('shows the clear action for a word alone or chips alone', () => {
        renderInput({appliedQuery: 'alpha'});
        expect(screen.getByRole('button', {name: 'Clear filters'})).not.toBeNull();

        cleanup();
        renderInput({selected: ['com.observe']});
        expect(screen.getByRole('button', {name: 'Clear filters'})).not.toBeNull();
    });

    it('empties the word and the chips with one clear action', () => {
        const {handleApplyQuery, handleClear} = renderInput({appliedQuery: 'alpha', selected: ['com.observe']});

        // The clear intent goes to the parent alone; it rewrites both URL params.
        fireEvent.click(screen.getByRole('button', {name: 'Clear filters'}));
        expect(handleClear).toHaveBeenCalledTimes(1);
        expect(handleApplyQuery).not.toHaveBeenCalled();
    });

    it('shows the filtered-of-total count in the field', () => {
        renderInput({countVisible: 1});

        const group = filterInput().closest('[data-slot=input-group]');
        if (!group) throw new Error('filter input group not found');
        const addons = group.querySelectorAll('[data-slot=input-group-addon]');
        expect(addons[addons.length - 1]?.textContent).toBe('1');
    });
});

describe('MethodsFilterInput draft vs applied query', () => {
    it('keeps typing local: the draft updates immediately and nothing is applied', () => {
        const {handleApplyQuery} = renderInput();

        const input = filterInput();
        input.focus();
        fireEvent.change(input, {target: {value: 'com.obs'}});

        expect(input.value).toBe('com.obs');
        expect(handleApplyQuery).not.toHaveBeenCalled();
    });

    it('applies the draft as the search query once typing settles', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.obs'}});
            act(() => {
                vi.advanceTimersByTime(300);
            });

            expect(handleApplyQuery).toHaveBeenCalledWith('com.obs');
        } finally {
            vi.useRealTimers();
        }
    });

    it('resets the debounce on every keystroke instead of applying each character', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com'}});
            act(() => {
                vi.advanceTimersByTime(200);
            });
            fireEvent.change(input, {target: {value: 'com.obs'}});
            act(() => {
                vi.advanceTimersByTime(200);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();

            act(() => {
                vi.advanceTimersByTime(100);
            });
            expect(handleApplyQuery).toHaveBeenCalledTimes(1);
            expect(handleApplyQuery).toHaveBeenLastCalledWith('com.obs');
        } finally {
            vi.useRealTimers();
        }
    });

    it('does not re-apply when the draft already matches the applied query', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, rerender} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.obs'}});
            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).toHaveBeenCalledTimes(1);

            rerender(); // the parent applied 'com.obs' into the URL
            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).toHaveBeenCalledTimes(1);
        } finally {
            vi.useRealTimers();
        }
    });

    it('follows the applied query when it changes outside the field, dropping the pending draft', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, setAppliedQuery} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.obs'}});
            // A back navigation restores an older applied query mid-debounce.
            setAppliedQuery('java.util');

            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();
            expect(filterInput().value).toBe('java.util');
        } finally {
            vi.useRealTimers();
        }
    });

    it('clears the draft and cancels the pending application when a package is selected', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, handleSelect} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.obs'}});
            fireEvent.click(screen.getByRole('option', {name: 'com.observe3'}));

            expect(handleSelect).toHaveBeenCalledWith('com.observe');
            expect(filterInput().value).toBe('');
            expect(screen.queryByRole('listbox')).toBeNull();

            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();
        } finally {
            vi.useRealTimers();
        }
    });

    it('cancels the pending application and keeps the applied query when a package chip is removed', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, handleRemove} = renderInput({
                appliedQuery: 'java.util',
                selected: ['com.observe'],
            });

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.obs'}});
            fireEvent.click(screen.getByRole('button', {name: 'Remove package com.observe'}));

            expect(handleRemove).toHaveBeenCalledWith('com.observe');
            expect(filterInput().value).toBe('java.util');

            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();
        } finally {
            vi.useRealTimers();
        }
    });

    it('cancels the pending application when the last package is removed with Backspace', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, handleRemove} = renderInput({
                appliedQuery: 'java.util',
                selected: ['com.observe'],
            });

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: ''}});
            fireEvent.keyDown(input, {key: 'Backspace'});

            expect(handleRemove).toHaveBeenCalledWith('com.observe');
            expect(filterInput().value).toBe('java.util');

            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();
        } finally {
            vi.useRealTimers();
        }
    });

    it('never applies a whitespace-only draft as the search query', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, handleSelect} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: '   '}});
            fireEvent.keyDown(input, {key: 'Enter'});
            act(() => {
                vi.advanceTimersByTime(300);
            });

            expect(handleSelect).not.toHaveBeenCalled();
            expect(handleApplyQuery).not.toHaveBeenCalled();
        } finally {
            vi.useRealTimers();
        }
    });

    it('applies an emptied draft to clear an existing applied query', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery} = renderInput({appliedQuery: 'com.obs'});

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: ''}});
            act(() => {
                vi.advanceTimersByTime(300);
            });

            expect(handleApplyQuery).toHaveBeenCalledWith('');
        } finally {
            vi.useRealTimers();
        }
    });

    it('cancels pending timers when unmounted', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, unmount} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.obs'}});

            unmount();
            act(() => {
                vi.advanceTimersByTime(300);
            });

            expect(handleApplyQuery).not.toHaveBeenCalled();
        } finally {
            vi.useRealTimers();
        }
    });

    it('prevents an obsolete pending timer from overwriting a newer query', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'first'}});
            act(() => {
                vi.advanceTimersByTime(200);
            });
            fireEvent.change(input, {target: {value: 'second'}});

            act(() => {
                vi.advanceTimersByTime(100);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();

            act(() => {
                vi.advanceTimersByTime(200);
            });
            expect(handleApplyQuery).toHaveBeenCalledTimes(1);
            expect(handleApplyQuery).toHaveBeenCalledWith('second');
        } finally {
            vi.useRealTimers();
        }
    });

    it('prevents a stale timer from overwriting a newer query after browser navigation', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, setAppliedQuery} = renderInput({appliedQuery: 'page1'});

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'pending query'}});

            act(() => {
                vi.advanceTimersByTime(200);
            });

            // Browser navigation updates appliedQuery to 'page2'
            setAppliedQuery('page2');

            // Advance time past the original 300ms debounce
            act(() => {
                vi.advanceTimersByTime(200);
            });

            expect(handleApplyQuery).not.toHaveBeenCalled();
            expect(filterInput().value).toBe('page2');
        } finally {
            vi.useRealTimers();
        }
    });

    it('applies only the new typing after an external update replaced the draft', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, setAppliedQuery} = renderInput({appliedQuery: 'old'});

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'pending'}});

            setAppliedQuery('external');
            expect(filterInput().value).toBe('external');

            fireEvent.change(input, {target: {value: 'newer'}});
            act(() => {
                vi.advanceTimersByTime(300);
            });

            // The draft typed before the external update is gone; only the
            // input typed after it is applied, once.
            expect(handleApplyQuery).toHaveBeenCalledTimes(1);
            expect(handleApplyQuery).toHaveBeenCalledWith('newer');
        } finally {
            vi.useRealTimers();
        }
    });

    it('clears the keyboard highlight when an external update replaces the query', () => {
        const {setAppliedQuery} = renderInput();

        fireEvent.click(filterInput());
        fireEvent.keyDown(filterInput(), {key: 'ArrowDown'});
        expect(filterInput().getAttribute('aria-activedescendant')).toBe(screen.getAllByRole('option')[0].id);

        // The highlighted package is still suggested, so only an explicit
        // reset keeps the active option from surviving the navigation.
        setAppliedQuery('com');

        expect(filterInput().value).toBe('com');
        expect(filterInput().getAttribute('aria-activedescendant')).toBeNull();
    });

    it('ensures clearing filters cannot be undone by a pending debounce', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, handleClear} = renderInput({appliedQuery: 'com.obs'});

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.observe.extra'}});

            act(() => {
                vi.advanceTimersByTime(150);
            });

            fireEvent.click(screen.getByRole('button', {name: 'Clear filters'}));
            expect(handleClear).toHaveBeenCalledTimes(1);
            expect(filterInput().value).toBe('');

            act(() => {
                vi.advanceTimersByTime(300);
            });

            expect(handleApplyQuery).not.toHaveBeenCalled();
            expect(filterInput().value).toBe('');
        } finally {
            vi.useRealTimers();
        }
    });

    it('ensures selecting a package cannot be undone by a pending debounce', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery, handleSelect} = renderInput();

            const input = filterInput();
            input.focus();
            fireEvent.change(input, {target: {value: 'com.obs'}});

            act(() => {
                vi.advanceTimersByTime(150);
            });

            fireEvent.click(screen.getByRole('option', {name: 'com.observe3'}));
            expect(handleSelect).toHaveBeenCalledWith('com.observe');
            expect(filterInput().value).toBe('');

            act(() => {
                vi.advanceTimersByTime(300);
            });

            expect(handleApplyQuery).not.toHaveBeenCalled();
            expect(filterInput().value).toBe('');
        } finally {
            vi.useRealTimers();
        }
    });

    it('does not trigger redundant filtering for whitespace-only changes', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery} = renderInput({appliedQuery: 'observe'});

            const input = filterInput();
            input.focus();

            // "observe" -> "observe "
            fireEvent.change(input, {target: {value: 'observe '}});
            expect(input.value).toBe('observe ');
            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();

            // "observe " -> "  observe   "
            fireEvent.change(input, {target: {value: '  observe   '}});
            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).not.toHaveBeenCalled();
        } finally {
            vi.useRealTimers();
        }
    });

    it('triggers filtering after 300ms for meaningful query changes', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery} = renderInput({appliedQuery: 'observe'});

            const input = filterInput();
            input.focus();

            // "observe" -> "observability"
            fireEvent.change(input, {target: {value: 'observability'}});
            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).toHaveBeenCalledTimes(1);
            expect(handleApplyQuery).toHaveBeenCalledWith('observability');

            // "observability" -> "" (clear search)
            fireEvent.change(input, {target: {value: ''}});
            act(() => {
                vi.advanceTimersByTime(300);
            });
            expect(handleApplyQuery).toHaveBeenCalledTimes(2);
            expect(handleApplyQuery).toHaveBeenLastCalledWith('');
        } finally {
            vi.useRealTimers();
        }
    });
});

describe('MethodsFilterInput suggestions', () => {
    it('opens the dropdown while typing and filters it by the typed word', () => {
        renderInput();

        typeIntoInput('com.obs', () => {
        });
        expect(screen.getByRole('listbox')).not.toBeNull();
        // Option text is "<name><count>"; the word narrows the list by prefix.
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['com.observe3', 'com.observe.demo2', 'com.observer1']);
        expect(screen.queryByText('java.util.concurrent')).toBeNull();
    });

    it('matches suggestions case-insensitively by prefix', () => {
        renderInput();

        typeIntoInput('COM.OBS', () => {
        });
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['com.observe3', 'com.observe.demo2', 'com.observer1']);
    });

    it('matches suggestions using case-insensitive substring matching', () => {
        renderInput();

        typeIntoInput('concurrent', () => {
        });
        expect(screen.getByRole('listbox')).not.toBeNull();
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['java.util.concurrent5']);

        typeIntoInput('UTIL', () => {
        });
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['java.util.concurrent5']);

        typeIntoInput('demo', () => {
        });
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['com.observe.demo2']);
    });

    it('never suggests an already-selected package', () => {
        renderInput({selected: ['com.observe']});
        typeIntoInput('com', () => {
        });
        // The selected com.observe (count 3) must be absent.
        expect(screen.getAllByRole('option').map(option => option.textContent))
            .toEqual(['com.observe.demo2', 'com.observer1']);
    });

    it('keeps the dropdown closed while typing a word that matches no package', () => {
        renderInput();

        typeIntoInput('alphaWorker', () => {
        });
        expect(screen.queryByRole('listbox')).toBeNull();
        // The word stays in the field as the draft search text.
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

    it('opens a loading dropdown when the field is clicked before the packages arrive', () => {
        renderInput({packages: [], packagesLoading: true});

        fireEvent.click(filterInput());

        expect(screen.getByRole('listbox')).not.toBeNull();
        expect(screen.getByText('Loading packages…')).not.toBeNull();
        expect(screen.queryByRole('option')).toBeNull();
    });

    it('keeps the loading dropdown open when typing has no current matches', () => {
        renderInput({packages: [], packagesLoading: true});

        typeIntoInput('no.match', () => {
        });

        expect(screen.getByRole('listbox')).not.toBeNull();
        expect(screen.getByText('Loading packages…')).not.toBeNull();
        expect(screen.getByRole('combobox').getAttribute('aria-expanded')).toBe('true');
    });

    it('closes the stale loading dropdown after loading ends with no matches', () => {
        const {setPackagesLoading} = renderInput({packages: [], packagesLoading: true});

        typeIntoInput('no.match', () => {
        });
        expect(screen.getByRole('listbox')).not.toBeNull();

        setPackagesLoading(false);

        expect(screen.queryByRole('listbox')).toBeNull();
        expect(screen.getByRole('combobox').getAttribute('aria-expanded')).toBe('false');
    });

    it('keeps the dropdown closed after typing no match when packages are loaded', () => {
        renderInput({packages: [], packagesLoading: false});

        typeIntoInput('no.match', () => {
        });

        expect(screen.queryByRole('listbox')).toBeNull();
        expect(screen.getByRole('combobox').getAttribute('aria-expanded')).toBe('false');
    });

    it('caps the rendered suggestions and states how many more match', () => {
        renderInput({packages: manyPackages(60)});

        fireEvent.click(filterInput());

        expect(screen.getAllByRole('option')).toHaveLength(50);
        expect(screen.getByText('60 matching')).not.toBeNull();
        expect(screen.getByText('Showing the first 50 of 60 matching packages. Keep typing to narrow the list.'))
            .not.toBeNull();
    });

    it('keeps keyboard navigation and matching working beyond the rendered cap', () => {
        renderInput({packages: manyPackages(60)});

        fireEvent.click(filterInput());
        fireEvent.keyDown(filterInput(), {key: 'ArrowDown'});
        // Only the visible slice participates: ArrowUp wraps to its last entry.
        fireEvent.keyDown(filterInput(), {key: 'ArrowUp'});
        const options = screen.getAllByRole('option');
        expect(options).toHaveLength(50);
        expect(filterInput().getAttribute('aria-activedescendant')).toBe(options[options.length - 1].id);
    });
});

describe('MethodsFilterInput keyboard selection', () => {
    it('selects the highlighted suggestion with Arrow keys and Enter', () => {
        const {handleSelect, handleApplyQuery} = renderInput();

        const input = typeIntoInput('com.observe', () => {
        });
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(input.getAttribute('aria-activedescendant')).toBe(
            screen.getAllByRole('option')[1].id,
        );
        fireEvent.keyDown(input, {key: 'Enter'});

        // Typing stays local; selecting a token reports the choice alone.
        expect(handleSelect).toHaveBeenCalledWith('com.observe.demo');
        expect(handleApplyQuery).not.toHaveBeenCalled();
        expect(filterInput().value).toBe('');
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('selects an exact package match on Enter without a highlighted suggestion', () => {
        const {handleSelect, handleApplyQuery} = renderInput();

        typeIntoInput('com.observe', () => {
        });
        fireEvent.keyDown(filterInput(), {key: 'Enter'});

        expect(handleSelect).toHaveBeenCalledWith('com.observe');
        expect(handleApplyQuery).not.toHaveBeenCalled();
        expect(filterInput().value).toBe('');
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('selects the first matching suggestion on Enter without a highlighted suggestion', () => {
        const {handleSelect, handleApplyQuery} = renderInput();

        typeIntoInput('com.obs', () => {
        });
        fireEvent.keyDown(filterInput(), {key: 'Enter'});

        expect(handleSelect).toHaveBeenCalledWith('com.observe');
        expect(handleApplyQuery).not.toHaveBeenCalled();
        expect(filterInput().value).toBe('');
    });

    it('applies the word as the search query on Enter when no package matches', () => {
        const {handleSelect, handleApplyQuery} = renderInput();

        typeIntoInput('no.such', () => {
        });
        fireEvent.keyDown(filterInput(), {key: 'Enter'});

        expect(handleSelect).not.toHaveBeenCalled();
        expect(handleApplyQuery).toHaveBeenCalledWith('no.such');
        expect(filterInput().value).toBe('no.such');
    });

    it('does nothing on Enter for a package that is already selected', () => {
        const {handleSelect, handleApplyQuery} = renderInput({selected: ['com.observe']});

        typeIntoInput('com.observe', () => {
        });
        fireEvent.keyDown(filterInput(), {key: 'Enter'});

        expect(handleSelect).not.toHaveBeenCalled();
        expect(handleApplyQuery).not.toHaveBeenCalled();
        expect(filterInput().value).toBe('com.observe');
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('cancels a pending debounce when Enter confirms an already-selected package', () => {
        vi.useFakeTimers();
        try {
            const {handleApplyQuery} = renderInput({selected: ['com.observe']});

            const input = filterInput();
            fireEvent.change(input, {target: {value: 'com.observe'}});
            fireEvent.keyDown(input, {key: 'Enter'});

            act(() => {
                vi.advanceTimersByTime(300);
            });

            expect(handleApplyQuery).not.toHaveBeenCalled();
        } finally {
            vi.useRealTimers();
        }
    });

    it('ignores empty input on Enter', () => {
        const {handleSelect, handleApplyQuery} = renderInput();

        const input = filterInput();
        input.focus();
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(handleSelect).not.toHaveBeenCalled();
        expect(handleApplyQuery).not.toHaveBeenCalled();
    });

    it('closes the listbox on Escape and keeps the draft', () => {
        renderInput();

        typeIntoInput('com.obs', () => {
        });
        expect(screen.getByRole('listbox')).not.toBeNull();

        fireEvent.keyDown(filterInput(), {key: 'Escape'});

        expect(screen.queryByRole('listbox')).toBeNull();
        expect(filterInput().value).toBe('com.obs');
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
        const {handleSelect, handleApplyQuery} = renderInput();

        fireEvent.click(filterInput());
        // Accessible option names are "<name><count>"; select the com.observe (count 3) suggestion.
        const option = screen.getByRole('option', {name: 'com.observe3'});
        // A real mouse click focuses the option before the click handler runs.
        option.focus();
        fireEvent.click(option);

        // Selecting a token reports the choice; the applied query is untouched.
        expect(handleSelect).toHaveBeenCalledWith('com.observe');
        expect(handleApplyQuery).not.toHaveBeenCalled();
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
        const {handleRemove} = renderInput({selected: ['com.observe']});

        const input = typeIntoInput('ali', () => {
        });
        fireEvent.keyDown(input, {key: 'Backspace'});

        expect(handleRemove).not.toHaveBeenCalled();
    });

    it('retains focus in the input after selecting a package suggestion', () => {
        const {handleSelect} = renderInput();

        const input = filterInput();
        input.focus();
        expect(document.activeElement).toBe(input);

        fireEvent.click(input);
        const option = screen.getByRole('option', {name: 'com.observe3'});
        fireEvent.click(option);

        expect(handleSelect).toHaveBeenCalledWith('com.observe');
        expect(document.activeElement).toBe(filterInput());
    });

    it('keeps highlighted suggestions valid when the suggestion list changes', () => {
        let packageList = PACKAGES;
        const handles = {
            handleApplyQuery: vi.fn(),
            handleSelect: vi.fn(),
            handleRemove: vi.fn(),
            handleClear: vi.fn(),
        };

        function DynamicHarness() {
            return (
                <MethodsFilterInput
                    appliedQuery=""
                    onApplyQuery={handles.handleApplyQuery}
                    packages={packageList}
                    selected={[]}
                    onSelect={handles.handleSelect}
                    onRemove={handles.handleRemove}
                    onClear={handles.handleClear}
                    countVisible={packageList.length}
                />
            );
        }

        const {rerender} = render(<DynamicHarness/>);
        const input = filterInput();
        fireEvent.click(input);
        fireEvent.keyDown(input, {key: 'ArrowUp'});
        const options = screen.getAllByRole('option');
        expect(input.getAttribute('aria-activedescendant')).toBe(options[options.length - 1].id);

        packageList = PACKAGES.filter(p => p.name !== 'java.util.concurrent');
        rerender(<DynamicHarness/>);

        expect(input.getAttribute('aria-activedescendant')).toBeNull();
    });
});
