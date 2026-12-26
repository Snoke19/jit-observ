package com.observe.domain.session;

import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.jitlog.parser.ParseConfiguration;
import io.javalin.http.Context;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionControllerParseConfigurationTest {

    @Mock
    private Context ctx;

    @Test
    void all_fields_are_required() {
        when(ctx.formParam("logFormat")).thenReturn(null);

        assertThatThrownBy(() -> SessionController.parseConfiguration(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("logFormat is required");

        when(ctx.formParam("logFormat")).thenReturn(" ");

        assertThatThrownBy(() -> SessionController.parseConfiguration(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("logFormat is required");

        when(ctx.formParam("logFormat")).thenReturn("hotspot");
        when(ctx.formParam("projectDirectory")).thenReturn(null);

        assertThatThrownBy(() -> SessionController.parseConfiguration(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("projectDirectory is required");

        when(ctx.formParam("projectDirectory")).thenReturn("   ");

        assertThatThrownBy(() -> SessionController.parseConfiguration(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("projectDirectory is required");
    }

    @Test
    void valid_configuration_is_accepted() {
        when(ctx.formParam("logFormat")).thenReturn("hotspot");
        when(ctx.formParam("projectDirectory")).thenReturn("/project");

        assertThatCode(() -> SessionController.parseConfiguration(ctx)).doesNotThrowAnyException();
    }

    @Test
    void configuration_contains_only_log_format_and_project_directory() {
        when(ctx.formParam("logFormat")).thenReturn("hotspot");
        when(ctx.formParam("projectDirectory")).thenReturn("/project");

        assertThat(SessionController.parseConfiguration(ctx))
            .isEqualTo(new ParseConfiguration(JitLogFormat.HOTSPOT, "/project"));
    }
}
