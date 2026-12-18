package com.observe.domain.compiled_methods;

import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.dto.methods.MethodsGeneralDto;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.exception.ReportFileNotFoundException;
import com.observe.exception.SessionNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompiledMethodServiceTest {

    private static final String WORKSPACE_ID = "11111111-1111-1111-1111-111111111111";
    private static final String SESSION_ID = "22222222-2222-2222-2222-222222222222";

    @Mock
    private CompiledMethodRepository compiledMethodRepository;

    @Mock
    private SessionRepository sessionRepository;

    private CompiledMethodService service;

    @BeforeEach
    void setUp() {
        service = new CompiledMethodService(compiledMethodRepository, sessionRepository);
    }

    @Test
    void rejects_a_session_that_does_not_belong_to_the_workspace() {
        when(sessionRepository.findByIdAndWorkspaceId(SESSION_ID, WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findReportMethods(WORKSPACE_ID, SESSION_ID, null, null))
            .isInstanceOf(SessionNotFoundException.class);

        verifyNoInteractions(compiledMethodRepository);
    }

    @Test
    void rejects_a_session_that_is_not_done() {
        Session running = Session.builder()
            .id(UUID.fromString(SESSION_ID))
            .state(Session.State.RUNNING)
            .build();
        when(sessionRepository.findByIdAndWorkspaceId(SESSION_ID, WORKSPACE_ID)).thenReturn(Optional.of(running));

        assertThatThrownBy(() -> service.findReportMethods(WORKSPACE_ID, SESSION_ID, null, null))
            .isInstanceOf(ReportFileNotFoundException.class);

        verifyNoInteractions(compiledMethodRepository);
    }

    @Test
    void queries_the_repository_with_trimmed_package_tokens_and_maps_the_result() {
        Session done = Session.builder()
            .id(UUID.fromString(SESSION_ID))
            .state(Session.State.DONE)
            .build();
        when(sessionRepository.findByIdAndWorkspaceId(SESSION_ID, WORKSPACE_ID)).thenReturn(Optional.of(done));
        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .memberName("compute")
            .classSignature("com.demo.Alpha")
            .build();
        when(compiledMethodRepository.findBySessionId(
            UUID.fromString(SESSION_ID),
            List.of("com.demo", "java.util"),
            "compute"))
            .thenReturn(List.of(method));

        MethodsGeneralDto result = service.findReportMethods(
            WORKSPACE_ID.toUpperCase(),
            SESSION_ID.toUpperCase(),
            " com.demo , , java.util ",
            "compute");

        assertThat(result.getMethods()).hasSize(1);
        assertThat(result.getMethods().get(0).getMethodName()).isEqualTo("compute");
        verify(sessionRepository).findByIdAndWorkspaceId(SESSION_ID, WORKSPACE_ID);
    }
}
