import {useSyncExternalStore} from 'react';

type DialogState<T> = { open: boolean; item: T | null };

export type ItemDialogStore<T> = {
    open: (item?: T) => void;
    close: () => void;
    setOpen: (open: boolean) => void;
    useDialogState: () => DialogState<T>;
};

export function createItemDialogStore<T>(): ItemDialogStore<T> {
    let state: DialogState<T> = {open: false, item: null};
    const listeners = new Set<() => void>();

    const notify = () => listeners.forEach((listener) => listener());

    const open = (item?: T) => {
        state = {open: true, item: item ?? null};
        notify();
    };
    const close = () => {
        state = {open: false, item: null};
        notify();
    };
    const setOpen = (next: boolean) => {
        state = next ? {open: true, item: state.item} : {open: false, item: null};
        notify();
    };

    const subscribe = (listener: () => void) => {
        listeners.add(listener);
        return () => listeners.delete(listener);
    };
    const getSnapshot = () => state;

    function useDialogState(): DialogState<T> {
        return useSyncExternalStore(subscribe, getSnapshot);
    }

    return {open, close, setOpen, useDialogState};
}