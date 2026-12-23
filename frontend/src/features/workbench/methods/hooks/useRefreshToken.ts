import {useEffect, useRef, useState} from 'react';

export function useRefreshToken(trigger: boolean): number {
    const [token, setToken] = useState(0);
    const wasTriggered = useRef(trigger);

    useEffect(() => {
        if (trigger && !wasTriggered.current) {
            setToken(t => t + 1);
        }
        wasTriggered.current = trigger;
    }, [trigger]);

    return token;
}