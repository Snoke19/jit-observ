package com.observe.analysis.report;

import com.observe.analysis.model.MethodProfile;
import com.observe.analysis.model.ModelInfo;
import com.observe.analysis.model.PackageNode;
import com.observe.analysis.model.ParserInfo;
import lombok.Getter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

@Getter
public final class ReportRunner implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final ParserInfo parserInfo;
    private final ModelInfo modelInfo;
    private final List<PackageNode> packages;
    private final List<MethodProfile> methods;
    private final Map<String, Integer> tagCensus;

    ReportRunner(ParserInfo parserInfo,
                 ModelInfo modelInfo,
                 List<PackageNode> packages,
                 List<MethodProfile> methods,
                 Map<String, Integer> tagCensus) {
        this.parserInfo = parserInfo;
        this.modelInfo = modelInfo;
        this.packages = packages;
        this.methods = methods;
        this.tagCensus = tagCensus;
    }

    public void print(JitReportPrinter printer) {
        printer.printParser(parserInfo);
        printer.printParseErrors(parserInfo.parseErrors);
        printer.printLogMessages(parserInfo.logMessages);
        printer.printModel(modelInfo);
        printer.printEvents(modelInfo);
        printer.printCompilerThreads(modelInfo);
        printer.printPackageTree(packages);
        printer.printMethods(methods);
        printer.printCoverage(tagCensus, modelInfo);
        printSummary();
    }

    private void printSummary() {
        long compiled = methods.stream().filter(m -> m.isCompiled).count();
        System.out.println();
        System.out.println("Done. Members: " + methods.size()
            + " | compiled methods: " + compiled);
    }
}