import {useCallback, useRef, useState} from 'react';

export type FieldValidation<Field extends string> = {
    field: Field | null;
    message: string | null;
};

/**
 * Form state for a dialog: values live in a ref (so typing does not re-render
 * the dialog), validation is shown after the first submit and re-run on change.
 * Values are read once at mount; dialogs reset by remounting (ItemDialogHost).
 */
export function useValidatedForm<Values extends object, Field extends string>(
    initialValues: Values,
    validate: (values: Values) => FieldValidation<Field>,
    setSubmitError: (message: string | null) => void,
) {
    const valuesRef = useRef<Values>({...initialValues});
    const [showErrors, setShowErrors] = useState(false);
    const [validation, setValidation] = useState<FieldValidation<Field>>({field: null, message: null});

    const handleChange = useCallback((patch: Partial<Values>) => {
        Object.assign(valuesRef.current, patch);
        setSubmitError(null);
        if (showErrors) {
            setValidation(validate(valuesRef.current));
        }
    }, [setSubmitError, showErrors, validate]);

    const validateNow = useCallback(() => {
        const result = validate(valuesRef.current);
        setShowErrors(true);
        setValidation(result);
        setSubmitError(null);
        return result;
    }, [setSubmitError, validate]);

    return {
        valuesRef,
        handleChange,
        validateNow,
        hasError: (field: Field) => showErrors && validation.field === field,
        errorMessage: (submitError: string | null) =>
            showErrors ? (validation.message ?? submitError) : submitError,
    };
}
