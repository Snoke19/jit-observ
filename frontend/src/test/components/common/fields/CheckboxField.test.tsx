import {useState} from 'react';
import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {CheckboxField} from '@/components/common/fields/CheckboxField.tsx';

/**
 * Controlled harness mirroring real usage (e.g. INCLUDE JDK SOURCES in the
 * create-session dialog): the parent owns the state and feeds it back in.
 */
function Harness({initial, disabled = false, onChange}: {
    initial: boolean;
    disabled?: boolean;
    onChange?: (value: boolean) => void;
}) {
    const [checked, setChecked] = useState(initial);
    return (
        <CheckboxField
            id="session-include-jdk-sources-input"
            label="INCLUDE JDK SOURCES"
            checked={checked}
            onChange={(value) => {
                onChange?.(value);
                setChecked(value);
            }}
            description="Resolve the JDK's src.zip for source viewing."
            disabled={disabled}
        />
    );
}

afterEach(() => {
    cleanup();
});

describe('CheckboxField label association', () => {
    it('associates the label natively via htmlFor on the id-carrying checkbox', () => {
        render(<Harness initial={false}/>);

        // The visible control is accessible by its label text.
        const checkbox = screen.getByRole('checkbox', {name: 'INCLUDE JDK SOURCES'});
        // The supplied id lands on Base UI's native checkbox input...
        const nativeInput = document.getElementById('session-include-jdk-sources-input');
        expect(nativeInput?.tagName).toBe('INPUT');
        expect(nativeInput?.getAttribute('type')).toBe('checkbox');
        // ...the label points back at it...
        expect(
            document.querySelector('label[for="session-include-jdk-sources-input"]'),
        ).not.toBeNull();
        // ...and Base UI wires the visible control to the label's stable id.
        const label = document.querySelector('label[for="session-include-jdk-sources-input"]');
        expect(label?.getAttribute('id')).toBe('session-include-jdk-sources-input-label');
        expect(checkbox.getAttribute('aria-labelledby')).toBe(label?.getAttribute('id'));
    });

    it('clicking the label text toggles the controlled checkbox', () => {
        const onChange = vi.fn();
        render(<Harness initial={false} onChange={onChange}/>);

        fireEvent.click(screen.getByText('INCLUDE JDK SOURCES'));

        expect(onChange).toHaveBeenCalledWith(true);
        expect(screen.getByRole('checkbox', {checked: true})).not.toBeNull();
    });

    it('clicking the checkbox itself toggles the controlled checkbox', () => {
        const onChange = vi.fn();
        render(<Harness initial={true} onChange={onChange}/>);

        fireEvent.click(screen.getByRole('checkbox'));

        expect(onChange).toHaveBeenCalledWith(false);
        expect(screen.getByRole('checkbox', {checked: false})).not.toBeNull();
    });

    it('renders controlled checked and unchecked states', () => {
        render(<Harness initial={true}/>);
        expect(screen.getByRole('checkbox', {checked: true})).not.toBeNull();
        expect(screen.queryByRole('checkbox', {checked: false})).toBeNull();

        cleanup();

        render(<Harness initial={false}/>);
        expect(screen.getByRole('checkbox', {checked: false})).not.toBeNull();
        expect(screen.queryByRole('checkbox', {checked: true})).toBeNull();
    });

    it('disabled checkboxes ignore clicks on both the control and the label', () => {
        const onChange = vi.fn();
        render(<Harness initial={false} disabled onChange={onChange}/>);

        const checkbox = screen.getByRole('checkbox');
        // The visible control is a span: disabled state is exposed as data-disabled.
        expect(checkbox.getAttribute('data-disabled')).not.toBeNull();

        fireEvent.click(screen.getByRole('checkbox'));
        fireEvent.click(screen.getByText('INCLUDE JDK SOURCES'));

        expect(onChange).not.toHaveBeenCalled();
        expect(screen.getByRole('checkbox', {checked: false})).not.toBeNull();
    });
});
