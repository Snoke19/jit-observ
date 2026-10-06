package com.observe.app.cli;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.analysis.parser.LogFormat;
import com.observe.analysis.parser.ParseCollector;
import com.observe.analysis.parser.ParserFactory;
import com.observe.analysis.report.JitReportBuilder;
import com.observe.analysis.report.JitReportPrinter;
import com.observe.analysis.report.ReportRunner;
import com.observe.analysis.report.ReportRunnerFactory;
import lombok.extern.slf4j.Slf4j;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

import java.io.File;
import java.util.concurrent.Callable;

@Slf4j
@Command(
    name = "jit-observ",
    mixinStandardHelpOptions = true,
    version = "1.0",
    description = "Analyze HotSpot JIT compilation logs."
)
public final class CommandLine implements Callable<Integer> {

    private static final int EXIT_OK = 0;
    private static final int EXIT_FAILED = 1;
    private static final int EXIT_USAGE = 2;

    private static final String DEFAULT_LOG = "hotspot.log";

    @Spec
    private CommandSpec spec;

    @Option(
        names = "--log",
        paramLabel = "<file>",
        description = "HotSpot log file."
    )
    private File logOption;

    @Parameters(
        index = "0",
        arity = "0..1",
        paramLabel = "<file>",
        description = "HotSpot log file (default: " + DEFAULT_LOG + ")."
    )
    private File positionalLogFile;

    @Option(
        names = "--filter",
        paramLabel = "<package>",
        description = "Keep only methods whose fully qualified name starts with this prefix."
    )
    private String filter;

    @Option(
        names = "--limit",
        paramLabel = "<N>",
        defaultValue = "50",
        description = "How many members to expand in detail; 0 = all. (default: ${DEFAULT-VALUE})"
    )
    private int limit;

    @Option(
        names = "--event-limit",
        paramLabel = "<N>",
        defaultValue = "200",
        description = "How many JIT events to print; 0 = all. (default: ${DEFAULT-VALUE})"
    )
    private int eventLimit;

    @Option(
        names = "--events",
        description = "Print the full list of JIT events."
    )
    private boolean showEvents;

    @Option(
        names = "--raw",
        description = "Print complete <task> XML trees and raw record attributes."
    )
    private boolean showRaw;

    @Option(
        names = "--raw-depth",
        paramLabel = "<N>",
        defaultValue = Integer.MAX_VALUE + "",
        description = "Maximum depth when expanding --raw; 0 = none, default = unlimited."
    )
    private int rawDepth;

    @Option(
        names = "--assembly",
        description = "Print disassembled machine code."
    )
    private boolean showAssembly;

    @Option(
        names = "--no-bytecode",
        description = "Do not print bytecode."
    )
    private boolean noBytecode;

    @Option(
        names = "--no-splitlog",
        description = "Do not print the split/header lines."
    )
    private boolean noSplitLog;

    @Option(
        names = "--format",
        paramLabel = "<format>",
        description = "Log format. Known formats: ${COMPLETION-CANDIDATES}. (default: ${DEFAULT-VALUE})",
        defaultValue = "HOTSPOT"
    )
    private LogFormat format;

    @Override
    public Integer call() {

        if (logOption != null && positionalLogFile != null) {
            return usageError("Specify the log file either with --log or as a positional argument, not both.");
        }

        File logFile = resolveLogFile();

        if (!logFile.exists()) {
            log.error("Log file not found: {}", logFile.getAbsolutePath());
            return EXIT_USAGE;
        }

        Options options;

        try {
            options = buildOptions();
        } catch (IllegalArgumentException e) {
            return usageError(e.getMessage());
        }

        log.info("Parsing: {}", logFile.getAbsolutePath());

        ParseCollector collected = new ParseCollector();
        ILogParser parser = parse(logFile, options, collected);

        if (parser == null) {
            return EXIT_FAILED;
        }

        ReportRunner runner = new ReportRunnerFactory(new JitReportBuilder(parser), logFile, options, collected).build();
        runner.print(new JitReportPrinter(new JitReportPrinter.Out(), options));

        return EXIT_OK;
    }

    private File resolveLogFile() {
        if (logOption != null) return logOption;
        if (positionalLogFile != null) return positionalLogFile;

        return new File(DEFAULT_LOG);
    }

    private Options buildOptions() {
        Options options = new Options();

        options.filter = filter;
        options.limit = limit;
        options.eventLimit = eventLimit;

        options.showEvents = showEvents;
        options.showRaw = showRaw;
        options.rawDepth = rawDepth;
        options.showAssembly = showAssembly;

        options.showBytecode = !noBytecode;
        options.showSplitLog = !noSplitLog;

        options.format = format;

        return options;
    }

    private static ILogParser parse(File logFile, Options options, ParseCollector collected) {
        ILogParser parser = ParserFactory.create(options.format, collected);

        try {
            parser.processLogFile(logFile, collected.errorListener());
            return parser;
        } catch (Exception e) {
            log.error("Failed to parse the JIT log.", e);
            return null;
        }
    }

    private int usageError(String message) {
        log.error(message);
        spec.commandLine().usage(System.err);
        return EXIT_USAGE;
    }
}
