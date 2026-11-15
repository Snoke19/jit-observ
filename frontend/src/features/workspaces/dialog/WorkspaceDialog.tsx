import {useState} from 'react';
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

export default function WorkspaceDialog({
                                            open,
                                            workspace,
                                            onOpenChange,
                                            onSubmit,
                                        }: WorkspaceDialogProps) {
    const creating = workspace === null;

    const {submitting, submitError, setSubmitError, handleOpenChange, submit} =
        useDialogSubmit({
            open,
            onOpenChange,
            formatError: (err) =>
                formatApiRequestError(creating ? 'Failed to create workspace' : 'Failed to update workspace', err)
        });

    const [name, setName] = useState(workspace?.name ?? '');
    const [description, setDescription] = useState(workspace?.description ?? '');
    const [showValidationErrors, setShowValidationErrors] = useState(false);

    const target = `${open}:${workspace?.id ?? 'new'}`;
    const [seededTarget, setSeededTarget] = useState(target);

    if (seededTarget !== target) {
        setSeededTarget(target);
        setName(workspace?.name ?? '');
        setDescription(workspace?.description ?? '');
        setShowValidationErrors(false);
        setSubmitError(null);
    }

    const handleNameChange = (next: string) => {
        setName(next);
        setSubmitError(null);
    };

    const handleSubmit = () => {
        const trimmedName = name.trim();
        const invalidName = !trimmedName || name.length > NAME_MAX_LENGTH;
        const invalidDescription = description.length > DESC_MAX_LENGTH;

        setShowValidationErrors(true);
        if (invalidName || invalidDescription) {
            setSubmitError(null);
            return;
        }

        setShowValidationErrors(false);
        setSubmitError(null);
        void submit(() => onSubmit(workspace?.id ?? null, {name: trimmedName, description}));
    };

    const hasNameError = showValidationErrors && (
        name.trim().length === 0 || name.length > NAME_MAX_LENGTH
    );
    const hasDescriptionError = showValidationErrors && description.length > DESC_MAX_LENGTH;
    const validationError = hasNameError
        ? name.trim().length === 0
            ? 'Validation Error: Workspace name is required before continuing.'
            : `Validation Error: Workspace name must be ${NAME_MAX_LENGTH} characters or fewer.`
        : hasDescriptionError
            ? `Validation Error: Description must be ${DESC_MAX_LENGTH} characters or fewer.`
            : null;

    return (
        <FormDialog
            open={open}
            onOpenChange={handleOpenChange}
            title={creating ? 'Create New Workspace' : 'Edit Workspace'}
            onSubmit={handleSubmit}
            submitting={submitting}
            error={validationError ?? submitError}
            submitLabel={creating ? 'Create Workspace' : 'Save Changes'}
            pendingLabel={creating ? 'Creating Workspace...' : 'Saving…'}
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
