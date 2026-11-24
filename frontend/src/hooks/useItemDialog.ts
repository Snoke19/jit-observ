import {useCallback, useState} from 'react';

export type ItemDialog<T> = {
    isOpen: boolean;
    item: T | null;
    open: (item?: T) => void;
    close: () => void;
    setOpen: (open: boolean) => void;
};

type ItemDialogState<T> =
    | { open: false; item: null }
    | { open: true; item: T | null };

const CLOSED = <T, >(): ItemDialogState<T> => ({open: false, item: null});

export function useItemDialog<T>(): ItemDialog<T> {
    const [state, setState] = useState<ItemDialogState<T>>(CLOSED<T>());

    const open = useCallback((item?: T) => setState({open: true, item: item ?? null}), []);
    const close = useCallback(() => setState(CLOSED<T>()), []);
    const setOpen = useCallback((next: boolean) => setState((current) =>
        next ? {open: true, item: current.item} : {open: false, item: null},
    ), []);

    return {isOpen: state.open, item: state.open ? state.item : null, open, close, setOpen};
}
