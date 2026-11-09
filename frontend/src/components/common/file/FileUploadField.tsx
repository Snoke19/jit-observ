import {type ChangeEvent, useEffect, useRef} from 'react';
import {Field, FieldDescription, FieldLabel} from '@/components/ui/field.tsx';
import {Input} from '@/components/ui/input.tsx';

type FileUploadFieldProps = {
    id: string;
    label: string;
    file: File | null;
    onFileChange: (file: File | null) => void;
    emptyHint: string;
    disabled?: boolean;
};

export function FileUploadField({
                                    id,
                                    label,
                                    file,
                                    onFileChange,
                                    emptyHint,
                                    disabled,
                                }: FileUploadFieldProps) {
    const inputRef = useRef<HTMLInputElement>(null);
    const helpId = `${id}-help`;

    useEffect(() => {
        if (!file && inputRef.current) {
            inputRef.current.value = '';
        }
    }, [file]);

    const handleChange = (event: ChangeEvent<HTMLInputElement>) => {
        onFileChange(event.target.files?.[0] ?? null);
    };

    return (
        <Field>
            <div className="flex w-full items-baseline justify-between gap-2">
                <FieldLabel htmlFor={id}>{label}</FieldLabel>

                {file && (
                    <span className="shrink-0 font-mono text-xs text-muted-foreground">
            {(file.size / 1024).toFixed(1)} KB
          </span>
                )}
            </div>

            <Input
                ref={inputRef}
                id={id}
                type="file"
                disabled={disabled}
                onChange={handleChange}
                className="cursor-pointer text-xs text-muted-foreground hover:bg-muted/50 file:mr-2 md:text-xs"
            />

            <FieldDescription id={helpId} title={file?.name} className="truncate text-xs">
                {emptyHint}
            </FieldDescription>
        </Field>
    );
}