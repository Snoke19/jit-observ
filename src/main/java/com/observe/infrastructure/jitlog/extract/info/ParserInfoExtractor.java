package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.analysis.ClasspathInfo;
import com.observe.domain.jitlog.analysis.ParseDiagnostics;
import com.observe.domain.jitlog.analysis.SessionMetadata;
import com.observe.domain.jitlog.extract.info.ParserInfo;

import java.nio.file.Path;
import java.util.Objects;

public class ParserInfoExtractor {

    private final ParserInfoContext context;

    public ParserInfoExtractor(ParserInfoContext context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public ParserInfo extract() {
        ParserInfo info = new ParserInfo();

        new MetadataExtractor(context.parser(), context.session()).extract(info);
        new LineCountExtractor(context.parser()).extract(info);
        new HeaderInfoExtractor(context.logFile(), context.session()).extract(info);

        info.setModelClassesCount(ModelClassCounter.count(context.parser().getModel().getPackageManager()));
        info.setLoggedClassLocationsCount(context.classpath().classLocations().size());

        new DiagnosticsExtractor(context.classpath(), context.diagnostics(), context.parser()).extract(info);

        return info;
    }

    public record ParserInfoContext(Path logFile,
                                    ILogParser parser,
                                    SessionMetadata session,
                                    ClasspathInfo classpath,
                                    ParseDiagnostics diagnostics) {

        public ParserInfoContext {
            Objects.requireNonNull(logFile, "logFile");
            Objects.requireNonNull(parser, "parser");
            Objects.requireNonNull(session, "session");
            Objects.requireNonNull(classpath, "classpath");
            Objects.requireNonNull(diagnostics, "diagnostics");
        }
    }
}
