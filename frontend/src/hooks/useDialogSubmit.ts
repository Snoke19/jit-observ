import {useCallback, useRef, useState} from 'react';

type UseDialogSubmitOptions = {
    /** Whether the dialog is currently open. */
    open: boolean;
    /** Callback to update the open state (typically from the dialog component). */
    onOpenChange: (open: boolean) => void;
    /** Converts a thrown error into a user-facing message string. */
    formatError: (error: unknown) => string;
};

/**
 * Return value of the submit action.
 * - 'success': close the dialog after the action completes.
 * - 'keep-open' (or void): keep the dialog open (e.g., validation failed on server).
 */
type SubmitResult = 'success' | 'keep-open';
type SubmitAction = () => Promise<SubmitResult | void> | SubmitResult | void;

/**
 * Hook that manages submission state (pending, error) for a dialog.
 * Handles duplicate-submit protection, error formatting, and auto-closing
 * the dialog on success while preventing it from closing mid-submit.
 */
export function useDialogSubmit({open, onOpenChange, formatError}: UseDialogSubmitOptions) {

    // Ref mirrors `submitting` state synchronously so we can block duplicate
    // submissions that happen before React has re-rendered with the new state.
    const submittingRef = useRef(false);
    const [submitting, setSubmitting] = useState(false);
    const [submitError, setSubmitError] = useState<string | null>(null);

    // Tracks the previous `open` value so we can detect transitions (open/close)
    // and clear stale errors without needing an effect.
    const [previousOpen, setPreviousOpen] = useState(open);

    // Detect open/close transitions during render and reset the error state.
    // This is the React-recommended pattern (adjusting state during render)
    // and avoids an extra effect + re-render cycle.
    if (previousOpen !== open) {
        setPreviousOpen(open);
        setSubmitError(null);
    }

    /**
     * Wraps `onOpenChange` to guard against closing while a submit is in flight
     * and to clear errors on close.
     */
    const handleOpenChange = useCallback((nextOpen: boolean) => {
        if (!nextOpen) {
            // Do not allow closing while an action is in progress; otherwise the
            // user could dismiss the dialog mid-request and lose feedback.
            if (submittingRef.current) return;

            setSubmitError(null);
        }

        onOpenChange(nextOpen);
    }, [onOpenChange]);

    /**
     * Runs the given submit action, tracking pending/error state.
     * - Ignores calls while a submit is already in flight.
     * - On success (or void return), closes the dialog.
     * - On error, formats the error, stores it, and keeps the dialog open.
     */
    const submit = useCallback(async (action: SubmitAction) => {
        if (submittingRef.current) return;

        submittingRef.current = true;
        setSubmitting(true);
        setSubmitError(null);

        let result: SubmitResult;

        try {
            // Treat a missing return value as success for convenience.
            result = (await action()) ?? 'success';
        } catch (error) {
            setSubmitError(formatError(error));
            result = 'keep-open';
        } finally {
            // Always release the lock and pending state, even on throw.
            submittingRef.current = false;
            setSubmitting(false);
        }

        // Only close the dialog once the action has fully succeeded.
        if (result === 'success') {
            onOpenChange(false);
        }
    }, [formatError, onOpenChange]);

    return {
        /** True while a submit action is running. */
        submitting,
        /** Current error message, or null if there is none. */
        submitError,
        /** Allows callers to set/clear the error manually (e.g., local validation). */
        setSubmitError,
        /** Use this as the dialog's onOpenChange handler. */
        handleOpenChange,
        /** Call with the action to execute on submit. */
        submit,
    };
}
