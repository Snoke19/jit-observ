package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.infrastructure.jitlog.extract.info.records.ClasspathInfo;
import com.observe.infrastructure.jitlog.extract.info.records.ParseDiagnostics;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    @Test
    void constructor_rejects_null_classpath() {
        assertThatThrownBy(() -> new DiagnosticsExtractor(null,
            new ParseDiagnostics(List.of(), List.of(), List.of()), mock(ILogParser.class)))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void constructor_rejects_null_diagnostics() {
        assertThatThrownBy(() -> new DiagnosticsExtractor(
            new ClasspathInfo(Set.of(), List.of()),
            null,
            mock(ILogParser.class)
        )).isInstanceOf(NullPointerException.class);
    }

    @Test
    void constructor_rejects_null_parser() {
        assertThatThrownBy(() -> new DiagnosticsExtractor(
            new ClasspathInfo(Set.of(), List.of()),
            new ParseDiagnostics(List.of(), List.of(), List.of()),
            null
        )).isInstanceOf(NullPointerException.class);
    }

    @Test
    void hidden_class_warning_is_appended_when_it_is_not_already_present() {
        ILogParser parser = mock(ILogParser.class);
        when(parser.isHiddenClassWarningNeeded()).thenReturn(true);
        when(parser.getHiddenClassWarningMessage()).thenReturn("Hidden classes missing");
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(new ClasspathInfo(Set.of(), List.of()),
            new ParseDiagnostics(List.of(), List.of(), List.of()), parser).extract(info);

        assertThat(info.getWarnings()).containsExactly("Hidden classes missing");
    }

    @Test
    void null_hidden_class_warning_message_is_not_added_and_does_not_throw() {
        ILogParser parser = mock(ILogParser.class);
        when(parser.isHiddenClassWarningNeeded()).thenReturn(true);
        when(parser.getHiddenClassWarningMessage()).thenReturn(null);
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(new ClasspathInfo(Set.of(), List.of()),
            new ParseDiagnostics(List.of(), List.of(), List.of()), parser).extract(info);

        assertThat(info.getWarnings()).isEmpty();
    }

    @Test
    void null_diagnostic_entries_are_currently_added_to_the_output_as_null() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), Arrays.asList("ok", null));
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of(), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).containsExactly("ok");
    }

    @Test
    void archive_message_without_a_trailing_colon_is_returned_completely_unsanitized() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), List.of("Could not read bytecode archive /home/alex/private/lib.jar"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of(), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings())
            .containsExactly("Could not read bytecode archive /home/alex/private/lib.jar");
    }

    @Test
    void identical_warning_text_from_classpath_and_diagnostics_is_not_deduplicated() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), List.of("duplicate warning text"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of("duplicate warning text"), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).containsExactly("duplicate warning text", "duplicate warning text");
    }

    @Test
    void archive_path_appearing_again_in_the_trailing_message_is_replaced_at_every_occurrence() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), List.of(
            "Could not read bytecode archive /home/alex/private/lib.jar: tried /home/alex/private/lib.jar and /home/alex/private/lib.jar.bak"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of(), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).containsExactly(
            "Could not read bytecode archive .../lib.jar: tried .../lib.jar and .../lib.jar.bak");
    }

    @Test
    void null_entry_in_diagnostics_parse_errors_list_does_not_throw_and_is_added_as_null() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), List.of());
        ParseDiagnostics diagnostics = new ParseDiagnostics(Arrays.asList("real error", null), List.of(), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getParseErrors()).containsExactly("real error");
    }

    @Test
    void null_entry_in_diagnostics_warnings_list_does_not_throw_and_is_added_as_null() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), List.of());
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), Arrays.asList(null, "real warning"), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).containsExactly("real warning");
    }

    @Test
    void null_entry_in_diagnostics_messages_list_does_not_throw_and_is_added_as_null() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), List.of());
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of(), Arrays.asList("real message", null));
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getParserMessages()).containsExactly("real message");
    }

    @Test
    void a_list_of_only_null_entries_produces_a_same_sized_list_of_nulls() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), Arrays.asList(null, null, null));
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of(), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).isEmpty();
    }

    @Test
    void null_entry_keeps_its_position_among_unrelated_real_entries() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), Arrays.asList("first", null, "third"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of(), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).containsExactly("first", "third");
    }

    @Test
    void null_entry_does_not_prevent_neighboring_path_prefixed_entries_from_being_sanitized() {
        ClasspathInfo classpath = new ClasspathInfo(Set.of(), Arrays.asList(
            null,
            "Could not read bytecode archive /home/alex/private/lib.jar: failed to open /home/alex/private/lib.jar",
            null));
        ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of(), List.of());
        ParserInfo info = new ParserInfo();

        new DiagnosticsExtractor(classpath, diagnostics, mock(ILogParser.class)).extract(info);

        assertThat(info.getWarnings()).containsExactly("Could not read bytecode archive .../lib.jar: failed to open .../lib.jar");
    }
}