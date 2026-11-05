package com.observe.session.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SessionTest {

    @Test
    void failed_preserves_all_fields_except_state_and_status() {
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        UUID id1 = UUID.randomUUID();
        Session session = Session.builder()
            .id(id1)
            .name("session-name")
            .state(Session.State.PENDING)
            .status(Session.Status.OK)
            .createdAt(createdAt)
            .reportPath("report.ser")
            .reportFileSize(42L)
            .workspaceId("workspace-id")
            .build();

        Session failed = session.failed();

        assertThat(failed.getId()).isEqualTo(id1);
        assertThat(failed.getName()).isEqualTo("session-name");
        assertThat(failed.getCreatedAt()).isEqualTo(createdAt);
        assertThat(failed.getWorkspaceId()).isEqualTo("workspace-id");
        assertThat(failed.getReportPath()).isEqualTo("report.ser");
        assertThat(failed.getReportFileSize()).isEqualTo(42L);
        assertThat(failed.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failed.getStatus()).isEqualTo(Session.Status.ERROR);
    }
}
