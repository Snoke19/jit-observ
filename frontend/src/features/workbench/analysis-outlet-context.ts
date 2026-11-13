import {useOutletContext} from 'react-router';
import type {ParserState, SessionHeader} from './hooks/useSessionWorkbench.ts';

export type AnalysisOutletContext = {
    workspaceId: string;
    sessionId: string;
    session: SessionHeader | null;
    parser: ParserState;
};

export function useAnalysisOutletContext(): AnalysisOutletContext {
    return useOutletContext<AnalysisOutletContext>();
}
