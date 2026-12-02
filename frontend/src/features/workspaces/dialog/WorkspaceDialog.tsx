import {useCallback} from 'react';
import {Folder} from 'lucide-react';
import {useDialogSubmit} from '@/hooks/useDialogSubmit.ts';
import {type FieldValidation, useValidatedForm} from '@/hooks/useValidatedForm.ts';
import {formatApiRequestError} from '@/lib/api/errors.ts';
import {FormDialog} from "@/components/common/dialog/FormDialog.tsx";
import {FieldGroup} from "@/components/ui/field.tsx";
import {FormTextField} from '@/components/common/fields/FormTextField.tsx';
import {FormTextAreaField} from '@/components/common/fields/FormTextAreaField.tsx';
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

function validateWorkspaceForm({name, description}: WorkspaceFormValues): FieldValidation<'name' | 'description'> {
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

    const {valuesRef, handleChange, validateNow, hasError, errorMessage} = useValidatedForm(
        {name: workspace?.name ?? '', description: workspace?.description ?? ''},
        validateWorkspaceForm,
        setSubmitError,
    );

    const handleNameChange = useCallback((name: string) => handleChange({name}), [handleChange]);
    const handleDescriptionChange = useCallback(
        (description: string) => handleChange({description}),
        [handleChange],
    );

    const handleSubmit = () => {
        if (validateNow().field) return;

        void submit(() => onSubmit(workspace?.id ?? null, {
            name: valuesRef.current.name.trim(),
            description: valuesRef.current.description.trim(),
        }));
    };

    return (
        <FormDialog
            open={open}
            onOpenChange={handleOpenChange}
            title={creating ? 'Create New Workspace' : 'Edit Workspace'}
            onSubmit={handleSubmit}
            submitting={submitting}
            error={errorMessage(submitError)}
            submitLabel={creating ? 'Create Workspace' : 'Save Changes'}
            pendingLabel={creating ? 'Creating Workspace...' : 'Saving...'}
        >
            <FieldGroup>
                <FormTextField
                    id="ws-name-input"
                    label="WORKSPACE NAME"
                    initialValue={workspace?.name ?? ''}
                    maxLength={NAME_MAX_LENGTH}
                    required={true}
                    hasError={hasError('name')}
                    icon={Folder}
                    placeholder="e.g., compiler-benchmarks-jdk21"
                    disabled={submitting}
                    onChange={handleNameChange}
                />
                <FormTextAreaField
                    id="ws-desc-input"
                    label="DESCRIPTION"
                    initialValue={workspace?.description ?? ''}
                    maxLength={DESC_MAX_LENGTH}
                    hasError={hasError('description')}
                    placeholder="Provide optional metadata, hypothesis, or hotspot flags…"
                    disabled={submitting}
                    onChange={handleDescriptionChange}
                />
            </FieldGroup>
        </FormDialog>
    );
}
