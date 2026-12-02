import {useCallback, useState} from 'react';
import {FormDialog} from "@/components/common/dialog/FormDialog.tsx";
import {FieldGroup} from "@/components/ui/field.tsx";
import {FormTextField} from '@/components/common/fields/FormTextField.tsx';
import {
    type CreateSessionFieldValues,
    SessionLogFileField,
    SessionLogFormatField,
    SessionNameField,
    type SessionNameSeed,
} from "./CreateSessionDialogFields.tsx";
import {useDialogSubmit} from "@/hooks/useDialogSubmit.ts";
import {type FieldValidation, useValidatedForm} from '@/hooks/useValidatedForm.ts';
import type {SessionUploadConfig} from "@/lib/api/types.ts";
import {LogFormat} from "@/lib/api/types/logFormat.ts";
import {formatApiRequestError} from "@/lib/api/errors.ts";

export type CreateSessionValues = {
    name: string;
    file: File;
    config: SessionUploadConfig;
};

type CreateSessionDialogProps = {
    open: boolean;
    onOpenChange: (open: boolean) => void;
    onSubmit: (values: CreateSessionValues) => void | Promise<void>;
};

const FILENAME_MAX_LENGTH = 128;
const PATH_MAX_LENGTH = 1024;
const DEFAULT_LOG_FORMAT = LogFormat.hotspot;
const CONFIG_FIELDS_ID = 'session-config-fields';

const EMPTY_FIELD_VALUES: CreateSessionFieldValues = {
    name: '',
    file: null,
    logFormat: DEFAULT_LOG_FORMAT,
    projectDirectory: '',
    jdkHome: '',
};

function validateSessionForm({name, file}: CreateSessionFieldValues): FieldValidation<'name' | 'file'> {
    const trimmedName = name.trim();
    if (!trimmedName) {
        return {field: 'name', message: 'Validation Error: Session name is required before continuing.'};
    }
    if (name.length > FILENAME_MAX_LENGTH) {
        return {
            field: 'name',
            message: `Validation Error: Session name must be ${FILENAME_MAX_LENGTH} characters or fewer.`
        };
    }
    if (!file) {
        return {field: 'file', message: 'Validation Error: A compilation log is required before continuing.'};
    }
    return {field: null, message: null};
}

export default function CreateSessionDialog({open, onOpenChange, onSubmit}: CreateSessionDialogProps) {
    const {submitting, submitError, setSubmitError, handleOpenChange, submit} =
        useDialogSubmit({
            open,
            onOpenChange,
            formatError: (err) =>
                formatApiRequestError('Failed to create session', err),
        });

    const [nameSeed, setNameSeed] = useState<SessionNameSeed>({value: ''});
    const {valuesRef, handleChange, validateNow, hasError, errorMessage} = useValidatedForm(
        EMPTY_FIELD_VALUES,
        validateSessionForm,
        setSubmitError,
    );

    const handleFieldChange = useCallback((patch: Partial<CreateSessionFieldValues>) => {
        if (patch.file && !valuesRef.current.name.trim()) {
            const name = patch.file.name.slice(0, FILENAME_MAX_LENGTH);
            setNameSeed({value: name});
            patch = {...patch, name};
        }
        handleChange(patch);
    }, [handleChange, valuesRef]);

    const handleProjectDirectoryChange = useCallback(
        (projectDirectory: string) => handleChange({projectDirectory}),
        [handleChange],
    );
    const handleJdkHomeChange = useCallback(
        (jdkHome: string) => handleChange({jdkHome}),
        [handleChange],
    );

    const handleSubmit = () => {
        const {name, file, logFormat, projectDirectory, jdkHome} = valuesRef.current;
        if (validateNow().field || !file) return;

        void submit(() => onSubmit({
            name,
            file,
            config: {
                logFormat,
                projectDirectory: projectDirectory.trim(),
                jdkHome: jdkHome.trim(),
            },
        }));
    };

    return (
        <FormDialog
            open={open}
            onOpenChange={handleOpenChange}
            dialogId="session-create-modal"
            title="Create New Session"
            onSubmit={handleSubmit}
            submitting={submitting}
            error={errorMessage(submitError)}
            submitLabel="Create session"
            pendingLabel="Creating session..."
        >
            <FieldGroup>
                <SessionNameField
                    seed={nameSeed}
                    nameMaxLength={FILENAME_MAX_LENGTH}
                    disabled={submitting}
                    hasError={hasError('name')}
                    onChange={handleFieldChange}
                />
                <SessionLogFileField
                    disabled={submitting}
                    onChange={handleFieldChange}
                />
                <FieldGroup id={CONFIG_FIELDS_ID}>
                    <SessionLogFormatField
                        defaultLogFormat={DEFAULT_LOG_FORMAT}
                        disabled={submitting}
                        onChange={handleFieldChange}
                    />
                    <FormTextField
                        id="session-project-directory-input"
                        label="PROJECT DIRECTORY"
                        initialValue=""
                        maxLength={PATH_MAX_LENGTH}
                        required={false}
                        disabled={submitting}
                        onChange={handleProjectDirectoryChange}
                    />
                    <FormTextField
                        id="session-jdk-home-input"
                        label="JDK HOME"
                        initialValue=""
                        maxLength={PATH_MAX_LENGTH}
                        required={false}
                        disabled={submitting}
                        onChange={handleJdkHomeChange}
                    />
                </FieldGroup>
            </FieldGroup>
        </FormDialog>
    );
}
