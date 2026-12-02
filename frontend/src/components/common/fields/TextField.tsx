import {memo} from 'react';
import type {LucideIcon} from 'lucide-react';
import {cn} from 'cn';
import {Field, FieldLabel} from '@/components/ui/field.tsx';
import {InputGroup, InputGroupAddon, InputGroupInput, InputGroupText} from '@/components/ui/input-group.tsx';

export type TextFieldProps = {
    id: string;
    label: string;
    value: string;
    onChange: (value: string) => void;
    maxLength: number;
    required: boolean;
    hasError?: boolean;
    icon?: LucideIcon;
    placeholder?: string;
    disabled?: boolean;
};

export const TextField = memo(function TextField({
                              id,
                              label,
                              value,
                              onChange,
                              maxLength,
                              required,
                              hasError = false,
                              icon: Icon,
                              placeholder,
                              disabled,
                          }: TextFieldProps) {
    const nearLimit = value.length >= maxLength - 8;

    return (
        <Field>
            <FieldLabel htmlFor={id}>{label}</FieldLabel>
            <InputGroup>
                <InputGroupInput
                    id={id}
                    type="text"
                    required={required}
                    maxLength={maxLength}
                    value={value}
                    onChange={(event) => onChange(event.target.value)}
                    placeholder={placeholder}
                    disabled={disabled}
                />
                {Icon && (
                    <InputGroupAddon>
                        <Icon aria-hidden="true"/>
                    </InputGroupAddon>
                )}
                <InputGroupAddon align="inline-end">
                    <InputGroupText
                        className={cn('font-mono text-xs tabular-nums', hasError ? 'text-destructive' : nearLimit && 'text-foreground',)}
                    >
                        {value.length}/{maxLength}
                    </InputGroupText>
                </InputGroupAddon>
            </InputGroup>
        </Field>
    );
});
