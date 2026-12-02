import {useCallback, useState} from 'react';
import {TextAreaField, type TextAreaFieldProps} from './TextAreaField.tsx';

type FormTextAreaFieldProps = Omit<TextAreaFieldProps, 'value' | 'onChange'> & {
    initialValue: string;
    onChange: (value: string) => void;
};

export function FormTextAreaField({initialValue, onChange, ...props}: FormTextAreaFieldProps) {
    const [value, setValue] = useState(initialValue);

    const handleChange = useCallback((next: string) => {
        setValue(next);
        onChange(next);
    }, [onChange]);

    return <TextAreaField {...props} value={value} onChange={handleChange}/>;
}
