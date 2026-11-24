import type {MouseEvent} from 'react';
import {useCallback} from 'react';
import {useNavigate} from 'react-router';

export function useTableRowNavigation(destination: string): (event: MouseEvent<HTMLTableRowElement>) => void {
    const navigate = useNavigate();

    return useCallback((event: MouseEvent<HTMLTableRowElement>) => {
        if ((event.target as HTMLElement).closest('a, button')) {
            return;
        }
        if (window.getSelection()?.toString()) {
            return;
        }
        navigate(destination);
    }, [navigate, destination]);
}
