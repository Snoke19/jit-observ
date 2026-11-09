import {Checkbox} from '@/components/ui/checkbox.tsx';
import {Field, FieldContent, FieldDescription, FieldLabel} from '@/components/ui/field.tsx';

type CheckboxFieldProps = {
    id: string;
    label: string;
    checked: boolean;
    onChange: (value: boolean) => void;
    description?: string;
    disabled?: boolean;
};

export function CheckboxField({
                                  id,
                                  label,
                                  checked,
                                  onChange,
                                  description,
                                  disabled,
                              }: CheckboxFieldProps) {
    return (
        <Field orientation="horizontal">
            <Checkbox
                id={id}
                checked={checked}
                onCheckedChange={(next) => onChange(Boolean(next))}
                disabled={disabled}
                className="mt-0.5"
            />
            <FieldContent>
                {/* Native label association: the checkbox control carries the id. */}
                <FieldLabel htmlFor={id}>{label}</FieldLabel>
                {description && <FieldDescription>{description}</FieldDescription>}
            </FieldContent>
        </Field>
    );
}
