import {Fragment, type ReactNode} from 'react';
import type {ItemDialogStore} from '@/hooks/createItemDialogStore.ts';

type ItemDialogHostProps<T extends { id: string }> = {
    store: ItemDialogStore<T>;
    remount?: boolean;
    children: (dialog: { open: boolean; item: T | null; setOpen: (open: boolean) => void }) => ReactNode;
};

export function ItemDialogHost<T extends { id: string }>({store, remount = false, children}: ItemDialogHostProps<T>) {
    const {open, item} = store.useDialogState();
    const dialog = children({open, item, setOpen: store.setOpen});
    return remount
        ? <Fragment key={`${open}:${item?.id ?? 'new'}`}>{dialog}</Fragment>
        : dialog;
}
