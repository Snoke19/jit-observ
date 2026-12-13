import {useCallback, useState} from 'react';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';

export type TimelineSelection = {
    readonly index: number | null;
    readonly select: (index: number | null) => void;
};

type TimelineSelectionState = {
    events: readonly CompilationTimelineEvent[];
    index: number | null;
};

export function useTimelineSelection(events: readonly CompilationTimelineEvent[]): TimelineSelection {
    const [state, setState] = useState<TimelineSelectionState>({
        events,
        index: null,
    });

    if (state.events !== events) {
        setState({events, index: null});
    }

    const select = useCallback((index: number | null) => {
        setState({events, index});
    }, [events]);

    return {
        index: state.events === events ? state.index : null,
        select,
    };
}