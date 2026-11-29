import {useCallback, useState} from 'react';
import {Folder} from 'lucide-react';
import {useDialogSubmit} from '@/hooks/useDialogSubmit.ts';
import {formatApiRequestError} from '@/lib/api/errors.ts';
import {FormDialog} from "@/components/common/dialog/FormDialog.tsx";
import {TextField} from "@/components/common/fields/TextField.tsx";
import {FieldGroup} from "@/components/ui/field.tsx";
import {TextAreaField} from "@/components/common/fields/TextAreaField.tsx";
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
const NAME_INPUT_ID = 'ws-name-input';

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

    const [name, setName] = useState(workspace?.name ?? '');
    const [description, setDescription] = useState(workspace?.description ?? '');
    const [showValidationErrors, setShowValidationErrors] = useState(false);

    const validation = validateWorkspaceForm(name, description);

    const handleNameChange = useCallback((next: string) => {
        setName(next);
        setSubmitError(null);
    }, [setName, setSubmitError]);

    const handleSubmit = () => {
        setShowValidationErrors(true);

        if (validation.field) {
            setSubmitError(null);
            return;
        }

        setSubmitError(null);
        void submit(() => onSubmit(workspace?.id ?? null, {
            name: name.trim(),
            description: description.trim(),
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
                <TextField
                    id={NAME_INPUT_ID}
                    label="WORKSPACE NAME"
                    value={name}
                    onChange={handleNameChange}
                    maxLength={NAME_MAX_LENGTH}
                    required={true}
                    hasError={hasNameError}
                    icon={Folder}
                    placeholder="e.g., compiler-benchmarks-jdk21"
                    disabled={submitting}
                />
                <TextAreaField
                    id="ws-desc-input"
                    label="DESCRIPTION"
                    value={description}
                    onChange={setDescription}
                    maxLength={DESC_MAX_LENGTH}
                    hasError={hasDescriptionError}
                    placeholder="Provide optional metadata, hypothesis, or hotspot flags…"
                    disabled={submitting}
                />
            </FieldGroup>
        </FormDialog>
    );
}
