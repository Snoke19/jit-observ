package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.NumberedLine;
import com.chrisnewland.jitwatch.model.SplitLog;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;

import java.util.List;
import java.util.Objects;

/**
 * Extracts line counts from the parsed log into {@link ParserInfo}.
 */
final class LineCountExtractor {

    private final ILogParser parser;

    LineCountExtractor(ILogParser parser) {
        this.parser = Objects.requireNonNull(parser, "parser");
    }

    private static int size(List<?> list) {
        return list == null ? 0 : list.size();
    }

    void extract(ParserInfo info) {
        SplitLog splitLog = parser.getSplitLog();
        List<NumberedLine> headerLines = splitLog == null || splitLog.getHeaderLines() == null
            ? List.of()
            : splitLog.getHeaderLines();
        info.setHeaderLines(headerLines.size());
        info.setClassLoaderLines(size(splitLog == null ? null : splitLog.getClassLoaderLines()));
        info.setCompilationLines(size(splitLog == null ? null : splitLog.getCompilationLines()));
        info.setAssemblyLines(size(splitLog == null ? null : splitLog.getAssemblyLines()));
    }
}
