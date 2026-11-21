package com.observe.session;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.session.MethodPackageService;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.model.Session;
import com.observe.exception.ReportFileNotFoundException;
import com.observe.exception.SessionNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("MethodPackageService")
@ExtendWith(MockitoExtension.class)
class MethodPackageServiceTest {

    @Nested
    @DisplayName("matchesAnyPackageFilter")
    class MatchesAnyPackageFilter {

        @Test
        void matches_the_token_package_and_its_sub_packages() {
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observe.Alpha", List.of("com.observe"))).isTrue();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observe.demo.Beta", List.of("com.observe"))).isTrue();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observe.demo.service.Deep", List.of("com.observe"))).isTrue();
        }

        @Test
        void rejects_partial_name_collisions_and_foreign_packages() {
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observer.Watch", List.of("com.observe"))).isFalse();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "org.observe.Alpha", List.of("com.observe"))).isFalse();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observed.deep.Thing", List.of("com.observe"))).isFalse();
        }

        @Test
        void applies_or_semantics_across_tokens() {
            List<String> tokens = List.of("com.observe", "java.util.concurrent");

            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "java.util.concurrent.Tool", tokens)).isTrue();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observe.demo.Beta", tokens)).isTrue();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observer.Watch", tokens)).isFalse();
        }

        @Test
        void ignores_blank_tokens_and_methods_without_a_class() {
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                "com.observe.Alpha", List.of("  ", ""))).isFalse();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                null, List.of("com.observe"))).isFalse();
            assertThat(MethodPackageService.matchesAnyPackageFilter(
                null, List.of())).isFalse();
        }
    }

    @Nested
    @DisplayName("getMethodPackages")
    class GetMethodPackages {

        @Test
        void looks_up_the_session_by_sessionId_first(@Mock SessionService sessionService) {
            when(sessionService.find(any(), any())).thenReturn(Optional.empty());
            MethodPackageService service = new MethodPackageService(sessionService);

            assertThatThrownBy(() -> service.getMethodPackages("ws-1", "sess-1"))
                .isInstanceOf(SessionNotFoundException.class);

            // The lookup is (sessionId, workspaceId); swapping the two made
            // /methods/packages 404 with SESSION_NOT_FOUND for valid sessions.
            verify(sessionService).find("sess-1", "ws-1");
        }

        @Test
        void answers_report_read_failed_when_the_report_has_no_methods_section(@Mock SessionService sessionService) {
            Session session = Session.builder().id(UUID.randomUUID()).build();
            when(sessionService.find("sess-1", "ws-1")).thenReturn(Optional.of(session));
            when(sessionService.findAnalysisReport(session, "sess-1"))
                .thenReturn(AnalysisReport.builder().compiledMethodsInfo(null).build());
            MethodPackageService service = new MethodPackageService(sessionService);

            assertThatThrownBy(() -> service.getMethodPackages("ws-1", "sess-1"))
                .isInstanceOf(ReportFileNotFoundException.class);
        }
    }
}
