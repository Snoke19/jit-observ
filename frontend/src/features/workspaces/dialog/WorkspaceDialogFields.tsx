import {useCallback, useState} from 'react';
import {Folder} from 'lucide-react';
import {TextField} from '@/components/common/fields/TextField.tsx';
import {TextAreaField} from '@/components/common/fields/TextAreaField.tsx';

type WorkspaceFieldProps = {
    initialValue: string;
    maxLength: number;
    disabled: boolean;
    hasError: boolean;
    onChange: (value: string) => void;
};

export function WorkspaceNameField({initialValue, maxLength, disabled, hasError, onChange}: WorkspaceFieldProps) {
    const [value, setValue] = useState(initialValue);

    const handleChange = useCallback((next: string) => {
        setValue(next);
        onChange(next);
    }, [onChange]);

    return (
        <TextField
            id="ws-name-input"
            label="WORKSPACE NAME"
            value={value}
            onChange={handleChange}
            maxLength={maxLength}
            required={true}
            hasError={hasError}
            icon={Folder}
            placeholder="e.g., compiler-benchmarks-jdk21"
            disabled={disabled}
        />
    );
}

export function WorkspaceDescriptionField({
                                              initialValue,
                                              maxLength,
                                              disabled,
                                              hasError,
                                              onChange
                                          }: WorkspaceFieldProps) {
    const [value, setValue] = useState(initialValue);

    const handleChange = useCallback((next: string) => {
        setValue(next);
        onChange(next);
    }, [onChange]);

    return (
        <TextAreaField
            id="ws-desc-input"
            label="DESCRIPTION"
            value={value}
            onChange={handleChange}
            maxLength={maxLength}
            hasError={hasError}
            placeholder="Provide optional metadata, hypothesis, or hotspot flags…"
            disabled={disabled}
        />
    );
}
