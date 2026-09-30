package com.observe.report;

import com.observe.command.Options;
import com.observe.model.MethodProfile;
import com.observe.model.ModelInfo;
import com.observe.model.PackageNode;
import com.observe.model.ParserInfo;
import com.observe.parser.ParseCollector;
import lombok.Getter;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Getter
public class ReportRunner {

    private final JitReportBuilder builder;
    private final File logFile;
    private final Options options;
    private final ParseCollector collected;
    private final JitReportPrinter printer;

    private final ParserInfo parserInfo;
    private final ModelInfo modelInfo;
    private final List<PackageNode> packages;
    private final List<MethodProfile> methods;
    private final Map<String, Integer> tagCensus;

    public ReportRunner(JitReportBuilder builder,
                        File logFile,
                        Options options,
                        ParseCollector collected) {
        this.builder = builder;
        this.logFile = logFile;
        this.options = options;
        this.collected = collected;
        this.printer = new JitReportPrinter(new JitReportPrinter.Out(), options);

        this.parserInfo = collectParserInfo();
        this.modelInfo = collectModelInfo();
        this.packages = collectPackages();
        this.methods = collectMethods();
        this.tagCensus = collectTagCensus();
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
        return applyFilter(all);
    }

    private List<MethodProfile> applyFilter(List<MethodProfile> all) {
        if (options.filter == null) {
            return all;
        }

        String prefix = options.filter;

        return all.stream()
            .filter(method -> fullyQualifiedNameWithPrefix(method, prefix))
            .collect(Collectors.toList());
    }

    private Map<String, Integer> collectTagCensus() {
        return builder.getTagCensus();
    }

    public void print() {
        printParserSections();
        printModelSections();
        printStructureSections();
        printMemberSections();
        printCoverageSection();
        printSummary();
    }

    private void printParserSections() {
        printer.printParser(parserInfo);
        printer.printParseErrors(parserInfo.parseErrors);
        printer.printLogMessages(parserInfo.logMessages);
    }

    private void printModelSections() {
        printer.printModel(modelInfo);
        printer.printEvents(modelInfo);
        printer.printCompilerThreads(modelInfo);
    }

    private void printStructureSections() {
        printer.printPackageTree(packages);
    }

    private void printMemberSections() {
        printer.printMethods(methods);
    }

    private void printCoverageSection() {
        printer.printCoverage(tagCensus, modelInfo);
    }

    private void printSummary() {
        long compiled = methods.stream().filter(m -> m.isCompiled).count();

        System.out.println();
        System.out.println("Done. Members: " + methods.size() + " | compiled methods: " + compiled);
    }

    private boolean fullyQualifiedNameWithPrefix(MethodProfile method, String prefix) {
        return method.fullyQualifiedName != null && method.fullyQualifiedName.startsWith(prefix);
    }
}