import {Search} from 'lucide-react';
import {Input} from '@/components/ui/input.tsx';

type SearchInputProps = {
    label: string;
    value: string;
    onValueChange: (value: string) => void;
    placeholder: string;
};

export function SearchInput({label, value, onValueChange, placeholder}: SearchInputProps) {
    return (
        <div className="relative">
            <Search
                aria-hidden="true"
                size={16}
                className="pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-muted-foreground"
            />
            <Input
                type="search"
                aria-label={label}
                value={value}
                onChange={(event) => onValueChange(event.target.value)}
                placeholder={placeholder}
                className="h-9 border-transparent bg-muted/50 pl-8"
            />
        </div>
    );
}
