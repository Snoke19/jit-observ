import {useCallback, useState} from 'react';

export type Disclosure = {
    isOpen: boolean;
    open: () => void;
    close: () => void;
    setOpen: (open: boolean) => void;
};

export function useDisclosure(): Disclosure {
    const [isOpen, setIsOpen] = useState(false);

    const open = useCallback(() => setIsOpen(true), []);
    const close = useCallback(() => setIsOpen(false), []);
    const setOpen = useCallback((next: boolean) => setIsOpen(next), []);

    return {isOpen, open, close, setOpen};
}
