package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.analysis.ClasspathInfo;
import com.observe.domain.jitlog.analysis.ParseDiagnostics;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DiagnosticsExtractorTest {

    @Test
    void sanitizes_known_path_fields_and_preserves_other_messages() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), List.of(
            "Skipped wildcard classpath entry from the JVM log: .../*",
            "Could not read bytecode archive /home/alex/private/lib.jar: failed to open /home/alex/private/lib.jar"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(
            List.of("ordinary parse error"),
            List.of("Skipped invalid lambda proxy dump directory from the JVM log: .../dump"),
            List.of("Adding configured classpath: file:/C:/Users/Alex/project/target/classes/",
                "Adding parsed classpath: file:/home/alex/.m2/repository/org/example/lib.jar",
                "ClassNotFoundException: com.example.Foo"));

        ParserInfo info = new ParserInfo();
        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).containsExactly(
            "Skipped wildcard classpath entry from the JVM log: .../*",
            "Could not read bytecode archive .../lib.jar: failed to open .../lib.jar",
            "Skipped invalid lambda proxy dump directory from the JVM log: .../dump");
        assertThat(info.getParserMessages()).containsExactly(
            "Adding configured classpath: target/classes",
            "Adding parsed classpath: maven:org/example/lib.jar",
            "ClassNotFoundException: com.example.Foo");
        assertThat(info.getParseErrors()).containsExactly("ordinary parse error");
    }

    @Test
    void collects_hidden_class_warning_once() {
        ILogParser parser = mock(ILogParser.class);
        when(parser.isHiddenClassWarningNeeded()).thenReturn(true);
        when(parser.getHiddenClassWarningMessage()).thenReturn("Hidden classes missing");
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of("Hidden classes missing"), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(new ClasspathInfo(Set.of(), List.of()), diagnostics, parser).extract(info);

        assertThat(info.getWarnings()).containsExactly("Hidden classes missing");
    }

    @Test
    void skips_hidden_class_warning_when_parser_provides_no_text() {
        ILogParser parser = mock(ILogParser.class);
        when(parser.isHiddenClassWarningNeeded()).thenReturn(true);
        when(parser.getHiddenClassWarningMessage()).thenReturn("  ");
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(new ClasspathInfo(Set.of(), List.of()),
            new ParseDiagnostics(List.of(), List.of(), List.of()), parser).extract(info);

        assertThat(info.getWarnings()).isEmpty();
    }

    @Test
    void ignores_hidden_class_message_when_warning_is_not_needed() {
        ILogParser parser = mock(ILogParser.class);
        when(parser.getHiddenClassWarningMessage()).thenReturn("Hidden classes missing");
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(new ClasspathInfo(Set.of(), List.of()),
            new ParseDiagnostics(List.of(), List.of(), List.of()), parser).extract(info);

        assertThat(info.getWarnings()).isEmpty();
    }
}
