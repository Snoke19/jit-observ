package com.observe.session;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.ReportSerializer;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.ReportFileNotFoundException;
import com.observe.exception.SessionNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionServiceMethodPackagesTest {

    @Mock
    private ReportSerializer reportSerializer;

    @Mock
    private SessionRepository sessionRepository;

    @Mock
    private SessionFileStore sessionFileStore;

    @Mock
    private WorkspaceRepository workspaceRepository;

    @TempDir
    private Path storeRoot;

    private SessionService service;

    @BeforeEach
    void setUp() {
        service = new SessionService(reportSerializer, sessionRepository, sessionFileStore, workspaceRepository);
    }

    @Test
    void looks_up_the_session_by_sessionId_first() {
        when(sessionRepository.findByIdAndWorkspaceId(any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findMethodPackages("ws-1", "sess-1"))
            .isInstanceOf(SessionNotFoundException.class);

        // The lookup is (sessionId, workspaceId); swapping the two made
        // /methods-packages 404 with SESSION_NOT_FOUND for valid sessions.
        verify(sessionRepository).findByIdAndWorkspaceId("sess-1", "ws-1");
    }

    @Test
    void answers_report_read_failed_when_the_report_has_no_methods_section() throws IOException {
        stubDoneSessionWithoutMethods();

        assertThatThrownBy(() -> service.findMethodPackages("ws-1", "sess-1"))
            .isInstanceOf(ReportFileNotFoundException.class);
    }

    @Test
    void counts_every_package_prefix_and_the_leaf_package() throws IOException {
        stubDoneSessionReport(CompiledMethodsInfo.of(List.of(
            CompiledMethodInfo.builder().classSignature("com.demo.service.Alpha").build(),
            CompiledMethodInfo.builder().classSignature("com.demo.service.Beta").build(),
            CompiledMethodInfo.builder().build()
        )));

        assertThat(service.findMethodPackages("ws-1", "sess-1"))
            .containsExactlyInAnyOrderEntriesOf(Map.of(
                "com", 2,
                "com.demo", 2,
                "com.demo.service", 2
            ));
    }

    private void stubDoneSessionWithoutMethods() throws IOException {
        stubDoneSessionReport(null);
    }

    private void stubDoneSessionReport(CompiledMethodsInfo methods) throws IOException {
        Path reportFile = Files.createFile(storeRoot.resolve("report.json"));
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .state(Session.State.DONE)
            .build();

        when(sessionRepository.findByIdAndWorkspaceId("sess-1", "ws-1")).thenReturn(Optional.of(session));
        when(sessionFileStore.find(any(), any())).thenReturn(Optional.of(reportFile));
        when(reportSerializer.read(any())).thenReturn(AnalysisReport.builder().compiledMethodsInfo(methods).build());
    }
}
