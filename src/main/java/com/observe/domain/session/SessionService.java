package com.observe.domain.session;

import com.observe.domain.jitlog.AnalysisReport;
import com.observe.domain.jitlog.CompilationTimelineEvent;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.jitlog.ParserInfo;
import com.observe.domain.session.dto.SessionListResponse;
import com.observe.domain.session.dto.SessionParseInfo;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.domain.session.dto.SessionSummaryResponse;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.report.SessionReportStore;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.ReportFileNotFoundException;
import com.observe.exception.SerializeReadException;
import com.observe.exception.SessionNotFoundException;
import com.observe.exception.WorkspaceMissingException;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.*;

@Slf4j
@RequiredArgsConstructor
public class SessionService {

    @NonNull
    private final SessionReportStore sessionReportStore;

    @NonNull
    private final SessionRepository sessionRepository;

    @NonNull
    private final WorkspaceRepository workspaceRepository;

    @NonNull
    private final SessionUploadProcessor uploadProcessor;

    public SessionResponse createAndUpload(String workspaceId,
                                           String sessionName,
                                           InputStream logStream,
                                           String fileName,
                                           JitLogFormat format) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(sessionName, "name");
        Objects.requireNonNull(logStream, "logStream");
        Objects.requireNonNull(format, "format");
        String normalizedWorkspaceId = workspaceId.toLowerCase(Locale.ROOT);

        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name(sessionName)
            .workspaceId(normalizedWorkspaceId)
            .state(Session.State.RUNNING)
            .createdAt(Instant.now())
            .build();

        try {
            sessionRepository.save(session, normalizedWorkspaceId);
        } catch (PersistenceConstraintViolationException exception) {
            if (exception.getType() == PersistenceConstraintViolationException.Type.FOREIGN_KEY) {
                log.debug("Cannot create session — workspace not found: workspaceId={}", normalizedWorkspaceId);
                throw new WorkspaceMissingException(normalizedWorkspaceId);
            }
            throw exception;
        }

        return uploadProcessor.process(session, logStream, fileName, format);
    }

    public void delete(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = sessionId.toLowerCase(Locale.ROOT);
        String workspace = workspaceId.toLowerCase(Locale.ROOT);

        if (!sessionRepository.deleteByIdAndWorkspaceId(id, workspace)) {
            throw new SessionNotFoundException(id);
        }

        try {
            sessionReportStore.delete(id);
        } catch (RuntimeException exception) {
            log.error("Session record deleted but filesystem cleanup failed: sessionId={}", id, exception);
        }
    }

    public SessionListResponse findSummariesByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = workspaceId.toLowerCase(Locale.ROOT);

        List<SessionSummaryResponse> sessionSummaries = sessionRepository.findByWorkspaceId(id).stream()
            .map(SessionSummaryResponse::new)
            .toList();

        String workspaceName = workspaceRepository.findById(id)
            .map(Workspace::name)
            .orElse(null);

        return new SessionListResponse(sessionSummaries, workspaceName);
    }

    public SessionParseInfo findReportParserInfo(String workspaceId, String sessionId) {
        Session session = findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        ParserInfo parserInfo = findAnalysisReport(session).getParserInfo();
        if (parserInfo == null) {
            throw new ReportFileNotFoundException(sessionId);
        }
        return new SessionParseInfo(session.getId().toString(), session.getState(), session.getStatus(), session.getName(), parserInfo);
    }

    public List<CompilationTimelineEvent> findCompilationTimeline(String workspaceId, String sessionId) {
        Session session = findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        List<CompilationTimelineEvent> timeline = findAnalysisReport(session).getCompilationTimeline();
        return timeline == null ? List.of() : timeline;
    }

    public Optional<Session> findByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = sessionId.toLowerCase(Locale.ROOT);
        String workspace = workspaceId.toLowerCase(Locale.ROOT);
        return sessionRepository.findByIdAndWorkspaceId(id, workspace);
    }

    public AnalysisReport findAnalysisReport(Session session) {
        String sessionId = session.getId().toString();
        if (!session.isDone()) {
            throw new ReportFileNotFoundException(sessionId);
        }

        try {
            return sessionReportStore.read(sessionId).orElseThrow(() -> new ReportFileNotFoundException(sessionId));
        } catch (IOException exception) {
            log.error("Failed to load report: sessionId={}", sessionId, exception);
            throw new SerializeReadException("Report could not be read", exception);
        }
    }
}