import {memo} from 'react';
import {cn} from 'cn';
import {Field, FieldLabel} from '@/components/ui/field.tsx';
import {InputGroup, InputGroupAddon, InputGroupText, InputGroupTextarea} from '@/components/ui/input-group.tsx';

export type TextAreaFieldProps = {
    id: string;
    label: string;
    value: string;
    onChange: (value: string) => void;
    maxLength: number;
    hasError?: boolean;
    placeholder?: string;
    disabled: boolean;
};

export const TextAreaField = memo(function TextAreaField({
                                  id,
                                  label,
                                  value,
                                  onChange,
                                  maxLength,
                                  hasError = false,
                                  placeholder,
                                  disabled,
                              }: TextAreaFieldProps) {
    const nearLimit = value.length >= maxLength - 8;

    return (
        <Field>
            <FieldLabel htmlFor={id}>{label}</FieldLabel>
            <InputGroup>
                <InputGroupTextarea
                    id={id}
                    maxLength={maxLength}
                    value={value}
                    onChange={(event) => onChange(event.target.value)}
                    placeholder={placeholder}
                    disabled={disabled}
                    className="min-h-10"
                />
                <InputGroupAddon align="block-end">
                    <InputGroupText
                        className={cn(
                            'ml-auto font-mono text-xs tabular-nums',
                            hasError ? 'text-destructive' : nearLimit && 'text-foreground',
                        )}
                    >
                        {value.length}/{maxLength}
                    </InputGroupText>
                </InputGroupAddon>
            </InputGroup>
        </Field>
    );
});
