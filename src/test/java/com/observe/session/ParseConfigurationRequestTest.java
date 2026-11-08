package com.observe.session;

import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseConfiguration;
import com.observe.domain.session.ParseConfigurationRequest;
import io.javalin.http.Context;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("ParseConfigurationRequest reads the multipart configuration fields")
class ParseConfigurationRequestTest {

    private final Context ctx = mock(Context.class);

    @Test
    @DisplayName("all fields omitted means every default: null scalars, no locations, null flags")
    void test_all_fields_omitted() {
        assertThat(ParseConfigurationRequest.readAndValidate(ctx))
            .isEqualTo(new ParseConfiguration(null, null, null, null, null, null, null));
    }

    @Test
    @DisplayName("supplied fields are mapped onto the configuration record")
    void test_supplied_fields_are_mapped() {
        when(ctx.formParam("logFormat")).thenReturn("hotspot");
        when(ctx.formParam("projectDirectory")).thenReturn("/project");
        when(ctx.formParams("classLocations")).thenReturn(List.of("/classes", "/dep.jar"));
        when(ctx.formParams("sourceLocations")).thenReturn(List.of("/src/main/java"));
        when(ctx.formParam("artifactsDirectory")).thenReturn("/artifacts");
        when(ctx.formParam("includeJdkSources")).thenReturn("false");
        when(ctx.formParam("jdkHome")).thenReturn("/jdk");

        assertThat(ParseConfigurationRequest.readAndValidate(ctx)).isEqualTo(new ParseConfiguration(
            LogFormat.HOTSPOT,
            "/project",
            List.of("/classes", "/dep.jar"),
            List.of("/src/main/java"),
            "/artifacts",
            false,
            "/jdk"));
    }

    @Test
    @DisplayName("an unknown logFormat key answers with the known keys listed")
    void test_unknown_log_format() {
        when(ctx.formParam("logFormat")).thenReturn("zing");

        assertThatThrownBy(() -> ParseConfigurationRequest.readAndValidate(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Unknown log format: 'zing'. Known formats: hotspot, j9, graal");
    }

    @Test
    @DisplayName("a non-boolean includeJdkSources field answers with the expected values")
    void test_invalid_include_jdk_sources() {
        when(ctx.formParam("includeJdkSources")).thenReturn("maybe");

        assertThatThrownBy(() -> ParseConfigurationRequest.readAndValidate(ctx))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid 'includeJdkSources' value: 'maybe'. Expected 'true' or 'false'");
    }
}
