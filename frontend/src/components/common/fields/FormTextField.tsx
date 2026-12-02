import {useCallback, useState} from 'react';
import {TextField, type TextFieldProps} from './TextField.tsx';

type FormTextFieldProps = Omit<TextFieldProps, 'value' | 'onChange'> & {
    initialValue: string;
    onChange: (value: string) => void;
};

export function FormTextField({initialValue, onChange, ...props}: FormTextFieldProps) {
    const [value, setValue] = useState(initialValue);

    const handleChange = useCallback((next: string) => {
        setValue(next);
        onChange(next);
    }, [onChange]);

    return <TextField {...props} value={value} onChange={handleChange}/>;
}
