package com.observe.domain.jitlog.analysis;

import com.chrisnewland.jitwatch.model.JITDataModel;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.extract.info.ParserInfoExtractor;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.jitlog.parser.execution.JitWatchEventCollector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnalysisMetadataTest {

    @Test
    void metadata_value_collections_are_defensively_copied_and_unmodifiable() {
        Set<String> locations = new LinkedHashSet<>(List.of("/classes"));
        List<String> warnings = new ArrayList<>(List.of("config warning"));
        ClasspathInfo classpath = new ClasspathInfo(locations, warnings);
        locations.add("/later");
        warnings.add("later warning");

        assertThat(classpath.classLocations()).containsExactly("/classes");
        assertThat(classpath.warnings()).containsExactly("config warning");
        assertThatThrownBy(() -> classpath.classLocations().add("/other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> classpath.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);

        List<String> errors = new ArrayList<>(List.of("error"));
        List<String> parserWarnings = new ArrayList<>(List.of("parser warning"));
        List<String> messages = new ArrayList<>(List.of("message"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(errors, parserWarnings, messages);
        errors.add("later error");
        parserWarnings.add("later warning");
        messages.add("later message");

        assertThat(diagnostics.parseErrors()).containsExactly("error");
        assertThat(diagnostics.warnings()).containsExactly("parser warning");
        assertThat(diagnostics.messages()).containsExactly("message");
        assertThatThrownBy(() -> diagnostics.parseErrors().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> diagnostics.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> diagnostics.messages().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void parser_info_propagates_session_metadata_classpath_and_diagnostics() {
        ILogParser parser = mock(ILogParser.class);
        JITDataModel model = mock(JITDataModel.class);
        when(parser.getModel()).thenReturn(model);
        when(parser.getVMCommand()).thenReturn("com.example.Main");
        when(parser.getParsedClasspath()).thenReturn(null);
        when(parser.getSplitLog()).thenReturn(null);
        when(parser.hasParseError()).thenReturn(true);
        when(parser.isHiddenClassWarningNeeded()).thenReturn(false);
        when(parser.getHiddenClassWarningMessage()).thenReturn("");
        when(model.getJDKMajorVersion()).thenReturn(21);
        when(model.getBaseTimestamp()).thenReturn(1234L);
        when(model.getEndOfLogTag()).thenReturn(new Tag("hotspot_log_done", "", true));

        ParserInfo info = new ParserInfoExtractor(
            parser,
            new SessionMetadata("session-1", "custom.log", JitLogFormat.HOTSPOT),
            new ClasspathInfo(Set.of("/configured/classes"), List.of("config warning")),
            new ParseDiagnostics(List.of("parse failure"), List.of("parser warning"), List.of("parser message"))
        ).extract();

        assertThat(info.getLogFile()).isEqualTo("custom.log");
        assertThat(info.getLogFormat()).isEqualTo(JitLogFormat.HOTSPOT.displayName());
        assertThat(info.getMainClass()).isEqualTo("com.example.Main");
        assertThat(info.isHasParseError()).isTrue();
        assertThat(info.getJdkMajorVersion()).isEqualTo(21);
        assertThat(info.getBaseTimestamp()).isEqualTo(1234L);
        assertThat(info.isParseCompleted()).isTrue();
        assertThat(info.getConfiguredClassLocations()).containsExactly("/configured/classes");
        assertThat(info.getWarnings()).containsExactly("config warning", "parser warning");
        assertThat(info.getParseErrors()).containsExactly("parse failure");
        assertThat(info.getParserMessages()).containsExactly("parser message");
    }

    @Test
    void collector_read_collections_do_not_expose_mutation() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        collector.handleError("title", "body");
        collector.handleErrorEntry("warning");
        collector.handleLogEntry("message");
        collector.handleJITEvent(null);

        assertThatThrownBy(() -> collector.parseErrors().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> collector.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> collector.messages().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> collector.jitEvents().add(null))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}
