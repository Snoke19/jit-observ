import {useCallback, useState} from 'react';
import {ChartNoAxesCombined} from 'lucide-react';
import {TextField} from '@/components/common/fields/TextField.tsx';
import {SelectField} from '@/components/common/fields/SelectField.tsx';
import {FileUploadField} from '@/components/common/file/FileUploadField.tsx';
import {LOG_FORMAT_LABELS, LogFormat, parseLogFormat} from '@/lib/api/types/logFormat.ts';

export type CreateSessionFieldValues = {
    name: string;
    file: File | null;
    logFormat: LogFormat;
    projectDirectory: string;
    jdkHome: string;
};

export type SessionNameSeed = {
    value: string;
};

const LOG_FORMAT_OPTIONS = Object.values(LogFormat).map((format) => ({
    value: format,
    label: LOG_FORMAT_LABELS[format],
}));

type SessionNameFieldProps = {
    seed: SessionNameSeed;
    nameMaxLength: number;
    disabled: boolean;
    hasError: boolean;
    onChange: (patch: Partial<CreateSessionFieldValues>) => void;
};

export function SessionNameField({seed, nameMaxLength, disabled, hasError, onChange}: SessionNameFieldProps) {
    const [name, setName] = useState('');
    const [appliedSeed, setAppliedSeed] = useState(seed);

    if (appliedSeed !== seed) {
        setAppliedSeed(seed);
        if (name !== seed.value) {
            setName(seed.value);
        }
    }

    const handleChange = useCallback((next: string) => {
        setName(next);
        onChange({name: next});
    }, [onChange, setName]);

    return (
        <TextField
            id="session-name-input"
            label="SESSION NAME"
            value={name}
            onChange={handleChange}
            required={true}
            hasError={hasError}
            maxLength={nameMaxLength}
            icon={ChartNoAxesCombined}
            placeholder="e.g., prod-service-startup.log"
            disabled={disabled}
        />
    );
}

type SessionLogFileFieldProps = {
    disabled: boolean;
    onChange: (patch: Partial<CreateSessionFieldValues>) => void;
};

export function SessionLogFileField({disabled, onChange}: SessionLogFileFieldProps) {
    const [file, setFile] = useState<File | null>(null);

    const handleFileChange = useCallback((selected: File | null) => {
        setFile(selected);
        onChange({file: selected});
    }, [onChange, setFile]);

    return (
        <FileUploadField
            id="session-log-file-input"
            label="COMPILATION LOG"
            file={file}
            onFileChange={handleFileChange}
            emptyHint="Click to select a compilation log file"
            disabled={disabled}
        />
    );
}

type SessionLogFormatFieldProps = {
    defaultLogFormat: LogFormat;
    disabled: boolean;
    onChange: (patch: Partial<CreateSessionFieldValues>) => void;
};

export function SessionLogFormatField({defaultLogFormat, disabled, onChange}: SessionLogFormatFieldProps) {
    const [logFormat, setLogFormat] = useState<LogFormat>(defaultLogFormat);

    const handleChange = useCallback((value: string) => {
        const format = parseLogFormat(value);
        if (format !== null) {
            setLogFormat(format);
            onChange({logFormat: format});
        }
    }, [onChange, setLogFormat]);

    return (
        <SelectField
            id="session-log-format-input"
            label="LOG FORMAT"
            value={logFormat}
            onChange={handleChange}
            options={LOG_FORMAT_OPTIONS}
            disabled={disabled}
        />
    );
}
