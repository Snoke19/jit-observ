package com.observe.domain.codecache;

import com.observe.domain.session.SessionService;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionNotFoundException;
import com.observe.infrastructure.jitlog.extract.cache.CodeCacheEventInfo;
import lombok.RequiredArgsConstructor;

import java.util.List;

@RequiredArgsConstructor
public class CodeCacheService {

    private final SessionService sessionService;

    public List<CodeCacheEventInfo> findCodeCacheEvents(String workspaceId, String sessionId) {
        Session session = sessionService.findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        List<CodeCacheEventInfo> events = sessionService.findAnalysisReport(session, sessionId).getCodeCacheEvents();

        return events == null ? List.of() : events;
    }
}
