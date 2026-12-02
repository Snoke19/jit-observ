import {useCallback, useEffect, useRef, useState} from 'react';

export function useDebouncedApply(appliedValue: string, onApply: (value: string) => void, delayMs: number) {
    const [draft, setDraftState] = useState(appliedValue);
    const [prevApplied, setPrevApplied] = useState(appliedValue);
    const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

    if (prevApplied !== appliedValue) {
        setPrevApplied(appliedValue);
        setDraftState(appliedValue);
    }

    const cancel = useCallback(() => {
        if (timerRef.current !== null) {
            clearTimeout(timerRef.current);
            timerRef.current = null;
        }
    }, []);

    useEffect(() => {
        cancel();
        return cancel;
    }, [appliedValue, cancel]);

    const isDifferent = useCallback((value: string) => value.trim() !== appliedValue.trim(), [appliedValue]);

    const setDraft = useCallback((value: string, options?: { immediate?: boolean }) => {
        setDraftState(value);
        cancel();
        if (!isDifferent(value)) return;

        if (options?.immediate) {
            onApply(value);
            return;
        }

        const timerId = setTimeout(() => {
            if (timerRef.current !== timerId) return;
            timerRef.current = null;
            onApply(value);
        }, delayMs);
        timerRef.current = timerId;
    }, [cancel, isDifferent, onApply, delayMs]);

    const applyNow = useCallback(() => setDraft(draft, {immediate: true}), [draft, setDraft]);
    const reset = useCallback(() => {
        cancel();
        setDraftState('');
    }, [cancel]);

    return {draft, setDraft, applyNow, reset, cancel};
}