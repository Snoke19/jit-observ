package com.observe.analysis.parser;

import com.observe.domain.analysis.parser.ParserEnvironment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ParserEnvironment")
class ParserEnvironmentTest {

    /**
     * {@link ParserEnvironment#PARSER_VERSION} is maintained by hand because
     * JITWatch 1.7.0 exposes no programmatic version accessor. This test pins
     * it to the {@code <jitwatch.version>} property in {@code pom.xml} — the
     * single source of truth the dependency's {@code <version>} and the
     * {@code systemPath} jar name both reference — so the reported parser
     * version cannot drift from the dependency actually on the classpath.
     */
    @Test
    @DisplayName("PARSER_VERSION matches the jitwatch dependency version declared in pom.xml")
    void test_parser_version_matches_the_jitwatch_dependency_version() throws IOException {
        String pom = Files.readString(Path.of("pom.xml"));

        Matcher matcher = Pattern
            .compile("<jitwatch\\.version>([^<]+)</jitwatch\\.version>")
            .matcher(pom);
        assertThat(matcher.find()).as("a <jitwatch.version> property in pom.xml").isTrue();

        assertThat(ParserEnvironment.PARSER_VERSION)
            .as("ParserEnvironment.PARSER_VERSION must be updated together with the jitwatch.version "
                + "property (and the lib/jitwatch-ui-<version> jar) in pom.xml")
            .isEqualTo(matcher.group(1).trim());
    }
}
