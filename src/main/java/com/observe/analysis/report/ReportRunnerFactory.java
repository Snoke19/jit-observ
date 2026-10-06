package com.observe.analysis.report;

import com.observe.analysis.model.MethodProfile;
import com.observe.analysis.model.ModelInfo;
import com.observe.analysis.model.PackageNode;
import com.observe.analysis.model.ParserInfo;
import com.observe.analysis.parser.ParseCollector;
import com.observe.app.cli.Options;

import java.io.File;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public final class ReportRunnerFactory {

    private final JitReportBuilder builder;
    private final File logFile;
    private final Options options;
    private final ParseCollector collected;

    public ReportRunnerFactory(JitReportBuilder builder, File logFile, Options options, ParseCollector collected) {
        this.builder = Objects.requireNonNull(builder, "builder");
        this.logFile = Objects.requireNonNull(logFile, "logFile");
        this.options = Objects.requireNonNull(options, "options");
        this.collected = Objects.requireNonNull(collected, "collected");
    }

    public ReportRunner build() {
        return new ReportRunner(
            collectParserInfo(),
            collectModelInfo(),
            collectPackages(),
            collectMethods(),
            builder.getTagCensus()
        );
    }

    private ParserInfo collectParserInfo() {
        ParserInfo info = builder.buildParserInfo(logFile.getAbsolutePath());
        info.parseErrors.addAll(collected.errors());
        info.logMessages.addAll(collected.messages());
        return info;
    }

    private ModelInfo collectModelInfo() {
        return builder.buildModelInfo();
    }

    private List<PackageNode> collectPackages() {
        return builder.buildPackageTree();
    }

    private List<MethodProfile> collectMethods() {
        List<MethodProfile> all = builder.buildAll();
        if (options.filter == null) return all;

        String prefix = options.filter;

        return all.stream()
            .filter(m -> m.fullyQualifiedName != null && m.fullyQualifiedName.startsWith(prefix))
            .collect(Collectors.toList());
    }
}