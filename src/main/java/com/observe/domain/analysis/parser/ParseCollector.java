package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Collects everything the JITWatch listeners report while a log is being parsed,
 * separated into the three severity channels JITWatch itself distinguishes by
 * <em>which listener method it calls</em> — never by inspecting message text:
 *
 * <ul>
 *   <li><strong>Errors</strong> — {@link ILogParseErrorListener#handleError}.
 *       In JITWatch 1.7.0 this fires at most once, at the end of parsing, and
 *       only when {@code ILogParser.hasParseError()} is set (the UI error
 *       dialog): {@code "title"} plus {@code "body"} joined as
 *       {@code "title: body"}.</li>
 *   <li><strong>Warnings</strong> — {@code ILogListener#handleErrorEntry}.
 *       Every JITWatch 1.7.0 call site of this channel is non-fatal: the parser
 *       continues after each one and none sets {@code hasParseError} (unresolvable
 *       members, ClassNotFoundException/NoClassDefFoundError, "Unexpected/Missing
 *       Compiler attribute", the hidden-class notice — which JITWatch itself
 *       names a warning). Entries are stored verbatim; no prefix is added.</li>
 *   <li><strong>Informational</strong> — {@code ILogListener#handleLogEntry},
 *       e.g. {@code "Adding configured classpath: ..."}. These are normal
 *       progress messages, not parsing problems.</li>
 * </ul>
 *
 * <p>Implements both listener interfaces so a single instance can be handed to the
 * parser constructor ({@code new HotSpotLogParser(collector)}, an {@link IJITListener})
 * and to {@code processLogFile(file, collector)} (an {@link ILogParseErrorListener}).
 * After parsing, {@link #parseErrors()}, {@link #warnings()} and {@link #messages()}
 * feed {@code ParserInfoExtractor.buildParserInfo(path, locations, collected)}.</p>
 */
public class ParseCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();

    /**
     * Errors reported via {@link ILogParseErrorListener#handleError}, one
     * {@code "title: body"} string, in the order they occurred. Empty unless the
     * parse failed ({@code ILogParser.hasParseError()}).
     */
    public List<String> parseErrors() {
        return Collections.unmodifiableList(parseErrors);
    }

    /**
     * Non-fatal parser diagnostics reported via {@code ILogListener#handleErrorEntry},
     * stored verbatim (no prefix), in the order they occurred. Empty when none.
     */
    public List<String> warnings() {
        return warnings;
    }

    /**
     * Informational progress entries reported via {@code ILogListener#handleLogEntry},
     * stored verbatim, in the order they occurred. Empty when none.
     */
    public List<String> messages() {
        return messages;
    }

    @Override
    public void handleError(String title, String body) {
        parseErrors.add(title + ": " + body);
    }

    @Override
    public void handleLogEntry(String entry) {
        messages.add(entry);
    }

    @Override
    public void handleErrorEntry(String entry) {
        warnings.add(entry);
    }

    @Override
    public void handleJITEvent(JITEvent event) {
        // not needed for ParserInfo
    }

    @Override
    public void handleReadStart() {
        // not needed for ParserInfo
    }

    @Override
    public void handleReadComplete() {
        // not needed for ParserInfo
    }
}
