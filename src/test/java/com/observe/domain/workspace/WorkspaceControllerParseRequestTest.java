package com.observe.domain.workspace;

import com.observe.domain.workspace.dto.WorkspaceRequest;
import com.observe.domain.workspace.validation.WorkspaceValidation;
import io.javalin.http.Context;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceControllerParseRequestTest {

    @Mock
    private Context ctx;

    @Test
    void trims_the_name_and_keeps_the_description_verbatim() {
        when(ctx.bodyAsClass(WorkspaceRequest.class)).thenReturn(new WorkspaceRequest("  ws  ", "  kept  "));

        WorkspaceRequest parsed = WorkspaceController.parseRequest(ctx);

        assertThat(parsed.name()).isEqualTo("ws");
        assertThat(parsed.description()).isEqualTo("  kept  ");
    }

    @Test
    void rejects_a_missing_body() {
        when(ctx.bodyAsClass(WorkspaceRequest.class)).thenReturn(null);

        assertThatThrownBy(() -> WorkspaceController.parseRequest(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("got null");
    }

    @Test
    void rejects_malformed_json() {
        when(ctx.bodyAsClass(WorkspaceRequest.class)).thenThrow(new IllegalStateException("bad json"));

        assertThatThrownBy(() -> WorkspaceController.parseRequest(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid JSON body");
    }

    @Test
    void rejects_a_blank_name() {
        when(ctx.bodyAsClass(WorkspaceRequest.class)).thenReturn(new WorkspaceRequest("   ", null));

        assertThatThrownBy(() -> WorkspaceController.parseRequest(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("'name' is required");
    }

    @Test
    void rejects_an_overlong_description() {
        when(ctx.bodyAsClass(WorkspaceRequest.class))
            .thenReturn(new WorkspaceRequest("ws", "d".repeat(WorkspaceValidation.MAX_DESCRIPTION_LENGTH + 1)));

        assertThatThrownBy(() -> WorkspaceController.parseRequest(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("at most 1024 characters");
    }
}
