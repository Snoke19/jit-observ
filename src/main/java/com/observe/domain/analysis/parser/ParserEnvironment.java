package com.observe.domain.analysis.parser;

/**
 * Parser environment metadata recorded on every report's {@code ParserInfo}.
 * These are facts about the software that parsed the log, not about the log
 * itself, so they are the same on every report this application version writes.
 *
 * <p>JITWatch 1.7.0 exposes no programmatic version accessor (checked the jar
 * manifest and {@code JITWatchConstants} — neither carries one), so the values
 * here are maintained by hand and must be updated together with the
 * {@code lib/jitwatch-*.jar} dependency in {@code pom.xml}.</p>
 */
public final class ParserEnvironment {

    /**
     * Name of the parser used for every report.
     */
    public static final String PARSER_NAME = "JITWatch";

    /**
     * Version of the parser dependency in {@code pom.xml}. Not read from the
     * jar at runtime — JITWatch 1.7.0 exposes no version API.
     */
    public static final String PARSER_VERSION = "1.7.0";

    /**
     * Display name of the log format parsed for every report.
     */
    public static final String LOG_FORMAT = LogFormat.HOTSPOT.displayName();

    private ParserEnvironment() {
    }
}
