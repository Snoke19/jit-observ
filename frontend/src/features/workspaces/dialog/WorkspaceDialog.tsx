import {useCallback, useRef, useState} from 'react';
import {useDialogSubmit} from '@/hooks/useDialogSubmit.ts';
import {formatApiRequestError} from '@/lib/api/errors.ts';
import {FormDialog} from "@/components/common/dialog/FormDialog.tsx";
import {FieldGroup} from "@/components/ui/field.tsx";
import {WorkspaceDescriptionField, WorkspaceNameField} from "./WorkspaceDialogFields.tsx";
import type {WorkspaceSummary} from "@/lib/api/types.ts";

export type WorkspaceFormValues = {
    name: string;
    description: string;
};

type WorkspaceDialogProps = {
    open: boolean;
    workspace: WorkspaceSummary | null;
    onOpenChange: (open: boolean) => void;
    onSubmit: (
        workspaceId: string | null,
        values: WorkspaceFormValues,
    ) => void | Promise<void>;
};

const NAME_MAX_LENGTH = 128;
const DESC_MAX_LENGTH = 1024;

type FieldValidation = { field: 'name' | 'description' | null; message: string | null };

function validateWorkspaceForm(name: string, description: string): FieldValidation {
    const trimmedName = name.trim();
    if (!trimmedName) {
        return {field: 'name', message: 'Validation Error: Workspace name is required before continuing.'};
    }
    if (name.length > NAME_MAX_LENGTH) {
        return {
            field: 'name',
            message: `Validation Error: Workspace name must be ${NAME_MAX_LENGTH} characters or fewer.`
        };
    }
    if (description.trim().length > DESC_MAX_LENGTH) {
        return {
            field: 'description',
            message: `Validation Error: Description must be ${DESC_MAX_LENGTH} characters or fewer.`
        };
    }
    return {field: null, message: null};
}

export default function WorkspaceDialog({
                                            open,
                                            workspace,
                                            onOpenChange,
                                            onSubmit,
                                        }: WorkspaceDialogProps) {

    const creating = workspace === null;

    const {submitting, submitError, setSubmitError, handleOpenChange, submit} = useDialogSubmit({
        open,
        onOpenChange,
        formatError: (err) =>
            formatApiRequestError(creating ? 'Failed to create workspace' : 'Failed to update workspace', err)
    });

    const [showValidationErrors, setShowValidationErrors] = useState(false);
    const [validation, setValidation] = useState<FieldValidation>({field: null, message: null});
    const valuesRef = useRef({
        name: workspace?.name ?? '',
        description: workspace?.description ?? '',
    });

    const handleNameChange = useCallback((name: string) => {
        valuesRef.current.name = name;
        setSubmitError(null);
        if (showValidationErrors) {
            setValidation(validateWorkspaceForm(name, valuesRef.current.description));
        }
    }, [setSubmitError, showValidationErrors]);

    const handleDescriptionChange = useCallback((description: string) => {
        valuesRef.current.description = description;
        setSubmitError(null);
        if (showValidationErrors) {
            setValidation(validateWorkspaceForm(valuesRef.current.name, description));
        }
    }, [setSubmitError, showValidationErrors]);

    const handleSubmit = () => {
        setShowValidationErrors(true);

        const result = validateWorkspaceForm(valuesRef.current.name, valuesRef.current.description);
        setValidation(result);

        if (result.field) {
            setSubmitError(null);
            return;
        }

        setSubmitError(null);
        void submit(() => onSubmit(workspace?.id ?? null, {
            name: valuesRef.current.name.trim(),
            description: valuesRef.current.description.trim(),
        }));
    };

    const hasNameError = showValidationErrors && validation.field === 'name';
    const hasDescriptionError = showValidationErrors && validation.field === 'description';

    return (
        <FormDialog
            open={open}
            onOpenChange={handleOpenChange}
            title={creating ? 'Create New Workspace' : 'Edit Workspace'}
            onSubmit={handleSubmit}
            submitting={submitting}
            error={showValidationErrors ? (validation.message ?? submitError) : submitError}
            submitLabel={creating ? 'Create Workspace' : 'Save Changes'}
            pendingLabel={creating ? 'Creating Workspace...' : 'Saving...'}
        >
            <FieldGroup>
                <WorkspaceNameField
                    initialValue={workspace?.name ?? ''}
                    maxLength={NAME_MAX_LENGTH}
                    disabled={submitting}
                    hasError={hasNameError}
                    onChange={handleNameChange}
                />
                <WorkspaceDescriptionField
                    initialValue={workspace?.description ?? ''}
                    maxLength={DESC_MAX_LENGTH}
                    disabled={submitting}
                    hasError={hasDescriptionError}
                    onChange={handleDescriptionChange}
                />
            </FieldGroup>
        </FormDialog>
    );
}
