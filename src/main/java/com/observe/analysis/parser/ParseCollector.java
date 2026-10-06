package com.observe.analysis.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects everything the JITWatch listeners report while a log is being parsed.
 *
 * <p>Implements both listener interfaces so a single instance can be handed to the
 * parser constructor ({@code new HotSpotLogParser(collector)}, an {@link IJITListener})
 * and to {@code processLogFile(file, collector)} (an {@link ILogParseErrorListener}).
 * After parsing, {@link #errors()} and {@link #messages()} feed
 * {@code JitReportBuilder.buildParserInfo(path, parseErrors, logMessages)} or
 * {@code ReportRunnerFactory}.</p>
 */
public class ParseCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> errors = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();

    /**
     * Parse errors reported via {@link ILogParseErrorListener#handleError},
     * one {@code "title: body"} string per error, in the order they occurred.
     */
    public List<String> errors() {
        return errors;
    }

    /**
     * Log and error entries reported via {@code ILogListener#handleLogEntry} and
     * {@code handleErrorEntry}, in the order they occurred.
     */
    public List<String> messages() {
        return messages;
    }

    @Override
    public void handleError(String title, String body) {
        errors.add(title + ": " + body);
    }

    @Override
    public void handleLogEntry(String entry) {
        messages.add(entry);
    }

    @Override
    public void handleErrorEntry(String entry) {
        messages.add("ERR: " + entry);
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
