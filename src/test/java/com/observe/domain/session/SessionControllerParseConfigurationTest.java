package com.observe.domain.session;

import io.javalin.http.Context;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

        when(ctx.formParam("projectDirectory")).thenReturn("/project");
        when(ctx.formParam("jdkHome")).thenReturn(null);

        assertThatThrownBy(() -> SessionController.parseConfiguration(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("jdkHome is required");

        when(ctx.formParam("jdkHome")).thenReturn("   ");

        assertThatThrownBy(() -> SessionController.parseConfiguration(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("jdkHome is required");
    }

    @Test
    void valid_configuration_is_accepted() {
        when(ctx.formParam("logFormat")).thenReturn("hotspot");
        when(ctx.formParam("projectDirectory")).thenReturn("/project");
        when(ctx.formParam("jdkHome")).thenReturn("/jdk");

        assertThatCode(() -> SessionController.parseConfiguration(ctx)).doesNotThrowAnyException();
    }
}
