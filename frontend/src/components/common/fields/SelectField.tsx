import type {LucideIcon} from 'lucide-react';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select.tsx';
import {Field, FieldLabel} from '@/components/ui/field.tsx';

export type SelectFieldOption = {
    value: string;
    label: string;
};

type SelectFieldProps = {
    id: string;
    label: string;
    value: string;
    onChange: (value: string) => void;
    options: SelectFieldOption[];
    icon?: LucideIcon;
    disabled?: boolean;
};

/** Controlled single-value select styled like the other form fields. */
export function SelectField({
                                id,
                                label,
                                value,
                                onChange,
                                options,
                                icon: Icon,
                                disabled,
                            }: SelectFieldProps) {
    return (
        <Field>
            <FieldLabel htmlFor={id}>{label}</FieldLabel>
            <Select
                value={value}
                onValueChange={(next) => onChange(String(next))}
                items={options.map((option) => ({value: option.value, label: option.label}))}
                disabled={disabled}
            >
                <SelectTrigger id={id} type="button">
                    {Icon && <Icon aria-hidden="true"/>}
                    <SelectValue/>
                </SelectTrigger>
                <SelectContent>
                    {options.map((option) => (
                        <SelectItem key={option.value} value={option.value}>
                            {option.label}
                        </SelectItem>
                    ))}
                </SelectContent>
            </Select>
        </Field>
    );
}
