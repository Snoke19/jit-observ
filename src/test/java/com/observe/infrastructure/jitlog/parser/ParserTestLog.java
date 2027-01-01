package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.jitlog.JitLogFormat;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.parser.execution.SerializedParseExecutor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Writes a real HotSpot log into a temp directory, parses it through the real
 * pipeline and assembles the analysis outcome — no JITWatch mocks.
 */
final class ParserTestLog {

    private ParserTestLog() {
    }

    static String wrap(String body) {
        return """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            %s
            <hotspot_log_done method_count='0' stamps='0.0'/>
            </hotspot_log>
            """.formatted(body);
    }

    static AnalysisReportAssembler.AnalysisOutcome assemble(Path tempDir, String logContent) throws Exception {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            Path log = tempDir.resolve("hotspot.log");
            Files.writeString(log, logContent);
            ClassLocationConfigurer.Configured configured =
                ClassLocationConfigurer.configureWithHeader(log, "hotspot.log");
            ParsedSession session = SerializedParseExecutor.execute(
                "session-1", JitLogFormat.HOTSPOT, log, "hotspot.log", configured);
            return AnalysisReportAssembler.assemble(session);
        } finally {
            Locale.setDefault(previous);
        }
    }
}
