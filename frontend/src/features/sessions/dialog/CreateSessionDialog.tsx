import {useState} from 'react';
import {ChartNoAxesCombined} from 'lucide-react';
import {FormDialog} from "@/components/common/dialog/FormDialog.tsx";
import {TextField} from "@/components/common/fields/TextField.tsx";
import {TextAreaField} from "@/components/common/fields/TextAreaField.tsx";
import {CheckboxField} from "@/components/common/fields/CheckboxField.tsx";
import {SelectField} from "@/components/common/fields/SelectField.tsx";
import {FieldGroup} from "@/components/ui/field.tsx";
import {useDialogSubmit} from "@/hooks/useDialogSubmit.ts";
import {FileUploadField} from "@/components/common/file/FileUploadField.tsx";
import type {SessionUploadConfig} from "@/lib/api/types.ts";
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
const LOCATIONS_MAX_LENGTH = 4000;
const CONFIG_FIELDS_ID = 'session-config-fields';
const LOG_FORMAT_OPTIONS = [
    {value: 'hotspot', label: 'HotSpot LogCompilation'},
    {value: 'j9', label: 'OpenJ9'},
    {value: 'graal', label: 'Graal VM'},
];
const DEFAULT_LOG_FORMAT = 'hotspot';

function parseLocationList(value: string): string[] {
    return value
        .split(/\r?\n/)
        .map((entry) => entry.trim())
        .filter((entry) => entry.length > 0);
}

export default function CreateSessionDialog({open, onOpenChange, onSubmit}: CreateSessionDialogProps) {
    const {submitting, submitError, setSubmitError, handleOpenChange, submit} =
        useDialogSubmit({
            open,
            onOpenChange,
            formatError: (err) =>
                formatApiRequestError('Failed to create session', err),
        });

    const [name, setName] = useState('');
    const [selectedFile, setSelectedFile] = useState<File | null>(null);
    const [showValidationErrors, setShowValidationErrors] = useState(false);
    const [logFormat, setLogFormat] = useState(DEFAULT_LOG_FORMAT);
    const [projectDirectory, setProjectDirectory] = useState('');
    const [classLocations, setClassLocations] = useState('');
    const [sourceLocations, setSourceLocations] = useState('');
    const [artifactsDirectory, setArtifactsDirectory] = useState('');
    const [includeJdkSources, setIncludeJdkSources] = useState(true);
    const [jdkHome, setJdkHome] = useState('');

    const [wasOpen, setWasOpen] = useState(open);
    if (wasOpen !== open) {
        setWasOpen(open);
        if (open) {
            setName('');
            setSelectedFile(null);
            setShowValidationErrors(false);
            setSubmitError(null);
            setLogFormat(DEFAULT_LOG_FORMAT);
            setProjectDirectory('');
            setClassLocations('');
            setSourceLocations('');
            setArtifactsDirectory('');
            setIncludeJdkSources(true);
            setJdkHome('');
        }
    }

    const handleFileChange = (file: File | null) => {
        setSelectedFile(file);
        setSubmitError(null);

        if (file && !name.trim()) {
            setName(file.name.slice(0, FILENAME_MAX_LENGTH));
        }
    };

    const handleNameChange = (next: string) => {
        setName(next);
        setSubmitError(null);
    };

    const handleSubmit = () => {
        const trimmedName = name.trim();
        const invalidName = !trimmedName || name.length > FILENAME_MAX_LENGTH;
        const invalidFile = !selectedFile;

        setShowValidationErrors(true);
        if (invalidName || invalidFile) {
            setSubmitError(null);
            return;
        }

        const classLocationEntries = parseLocationList(classLocations);
        const sourceLocationEntries = parseLocationList(sourceLocations);
        const config: SessionUploadConfig = {
            logFormat,
            ...(projectDirectory.trim() ? {projectDirectory: projectDirectory.trim()} : {}),
            ...(classLocationEntries.length > 0 ? {classLocations: classLocationEntries} : {}),
            ...(sourceLocationEntries.length > 0 ? {sourceLocations: sourceLocationEntries} : {}),
            ...(artifactsDirectory.trim() ? {artifactsDirectory: artifactsDirectory.trim()} : {}),
            includeJdkSources,
            ...(jdkHome.trim() ? {jdkHome: jdkHome.trim()} : {}),
        };

        setShowValidationErrors(false);
        setSubmitError(null);
        void submit(() => onSubmit({
            name: trimmedName,
            file: selectedFile,
            config,
        }));
    };

    const hasNameError = showValidationErrors && (
        name.trim().length === 0 || name.length > FILENAME_MAX_LENGTH
    );
    const hasFileError = showValidationErrors && !selectedFile;
    const validationError = hasNameError ?
        name.trim().length === 0
            ? 'Validation Error: Session name is required before continuing.'
            : `Validation Error: Session name must be ${FILENAME_MAX_LENGTH} characters or fewer.`
        : hasFileError
            ? 'Validation Error: A compilation log is required before continuing.'
            : null;

    return (
        <FormDialog
            open={open}
            onOpenChange={handleOpenChange}
            dialogId="session-create-modal"
            title="Create New Session"
            onSubmit={handleSubmit}
            submitting={submitting}
            error={validationError ?? submitError}
            submitLabel="Create session"
            pendingLabel="Creating session..."
        >
            <FieldGroup>
                <TextField
                    id="session-name-input"
                    label="SESSION NAME"
                    value={name}
                    onChange={handleNameChange}
                    required={true}
                    hasError={hasNameError}
                    maxLength={FILENAME_MAX_LENGTH}
                    icon={ChartNoAxesCombined}
                    placeholder="e.g., prod-service-startup.log"
                    disabled={submitting}
                />
                <FileUploadField
                    id="session-log-file-input"
                    label="COMPILATION LOG"
                    file={selectedFile}
                    onFileChange={handleFileChange}
                    emptyHint="Click to select a compilation log file"
                    disabled={submitting}
                />
                <FieldGroup id={CONFIG_FIELDS_ID}>
                    <SelectField
                        id="session-log-format-input"
                        label="LOG FORMAT"
                        value={logFormat}
                        onChange={setLogFormat}
                        options={LOG_FORMAT_OPTIONS}
                        disabled={submitting}
                    />
                    <TextField
                        id="session-project-directory-input"
                        label="PROJECT DIRECTORY"
                        value={projectDirectory}
                        onChange={setProjectDirectory}
                        maxLength={PATH_MAX_LENGTH}
                        required={false}
                        disabled={submitting}
                    />
                    <TextAreaField
                        id="session-class-locations-input"
                        label="CLASS LOCATIONS"
                        value={classLocations}
                        onChange={setClassLocations}
                        maxLength={LOCATIONS_MAX_LENGTH}
                        disabled={submitting}
                    />
                    <TextAreaField
                        id="session-source-locations-input"
                        label="SOURCE LOCATIONS"
                        value={sourceLocations}
                        onChange={setSourceLocations}
                        maxLength={LOCATIONS_MAX_LENGTH}
                        disabled={submitting}
                    />
                    <TextField
                        id="session-artifacts-directory-input"
                        label="ARTIFACTS DIRECTORY"
                        value={artifactsDirectory}
                        onChange={setArtifactsDirectory}
                        maxLength={PATH_MAX_LENGTH}
                        required={false}
                        disabled={submitting}
                    />
                    <CheckboxField
                        id="session-include-jdk-sources-input"
                        label="INCLUDE JDK SOURCES"
                        checked={includeJdkSources}
                        onChange={setIncludeJdkSources}
                        description="Resolve the JDK's src.zip for source viewing."
                        disabled={submitting}
                    />
                    <TextField
                        id="session-jdk-home-input"
                        label="JDK HOME"
                        value={jdkHome}
                        onChange={setJdkHome}
                        maxLength={PATH_MAX_LENGTH}
                        required={false}
                        disabled={submitting}
                    />
                </FieldGroup>
            </FieldGroup>
        </FormDialog>
    );
}
