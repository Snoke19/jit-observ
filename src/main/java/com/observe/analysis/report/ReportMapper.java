package com.observe.analysis.report;

import com.google.protobuf.InvalidProtocolBufferException;
import com.observe.analysis.model.HeaderLine;
import com.observe.analysis.model.ParserInfo;
import com.observe.analysis.report.proto.ReportProto;

import java.util.Objects;

/**
 * Maps between the domain report and the Protobuf persistence model
 * ({@code report.proto} → {@code ReportProto}).
 *
 * <p>Conventions:</p>
 * <ul>
 *   <li>plain proto3 {@code string} fields round-trip as null on the domain side
 *       when unset (proto3 has no null — the mapper treats "" as unset);</li>
 *   <li>{@code optional} proto strings ({@code hidden_class_warning},
 *       {@code disassembler_filename}, {@code disassembler_library_path}) keep a
 *       real null, checked with the generated {@code has*} methods;</li>
 *   <li>the repeated list fields are copied element-wise — domain lists are never
 *       aliased by the proto message and vice versa;</li>
 *   <li>every written report is stamped with {@link #REPORT_FORMAT_VERSION};
 *       files claiming a newer version are rejected (see
 *       {@link #fromProto(ReportProto.Report)}).</li>
 * </ul>
 *
 * <p>Keep in sync with {@code report.proto}: every domain field must appear in
 * both directions, otherwise save/load silently loses data.</p>
 */
public final class ReportMapper {

    /**
     * Current persisted report format version, stamped on every written file.
     * Version {@code 0} means a pre-version file (same schema, field unset).
     */
    public static final int REPORT_FORMAT_VERSION = 1;

    private ReportMapper() {
    }

    /**
     * Maps a domain report to its Protobuf representation. A null
     * {@code parserInfo} piece maps to an unset {@code parser_info} field.
     * The output always carries the current {@link #REPORT_FORMAT_VERSION}.
     */
    public static ReportProto.Report toProto(ReportRunner report) {
        Objects.requireNonNull(report, "report");

        ParserInfo info = report.parserInfo();
        ReportProto.Report.Builder b = ReportProto.Report.newBuilder();
        b.setFormatVersion(REPORT_FORMAT_VERSION);

        if (info != null) {
            b.setParserInfo(toProto(info));
        }

        return b.build();
    }

    /**
     * Rebuilds a domain report from its Protobuf representation.
     *
     * @throws InvalidProtocolBufferException when the file claims a format
     *         version newer than {@link #REPORT_FORMAT_VERSION}. Callers treat
     *         this like corruption: parser-info answers {@code 422} and startup
     *         reconciliation marks the session {@code FAILED} so only a
     *         re-upload (which overwrites the file) can recover it.
     */
    public static ReportRunner fromProto(ReportProto.Report proto) throws InvalidProtocolBufferException {
        Objects.requireNonNull(proto, "proto");
        if (proto.getFormatVersion() > REPORT_FORMAT_VERSION) {
            throw new InvalidProtocolBufferException(
                "Unsupported report format version " + proto.getFormatVersion()
                    + " (reader supports up to " + REPORT_FORMAT_VERSION + ")");
        }
        ParserInfo info = new ParserInfo();

        if (proto.hasParserInfo()) {
            copyFromProto(proto.getParserInfo(), info);
        }

        return new ReportRunner(info);
    }

    static ReportProto.ParserInfo toProto(ParserInfo info) {
        ReportProto.ParserInfo.Builder parseInfoProto = ReportProto.ParserInfo.newBuilder();

        if (info.getLogFile() != null) parseInfoProto.setLogFile(info.getLogFile());
        if (info.getVmCommand() != null) parseInfoProto.setVmCommand(info.getVmCommand());

        parseInfoProto.setJdkMajorVersion(info.getJdkMajorVersion());
        parseInfoProto.setBaseTimestamp(info.getBaseTimestamp());
        parseInfoProto.addAllLocatedClasses(info.getLocatedClasses());
        parseInfoProto.addAllModelParseErrors(info.getModelParseErrors());
        parseInfoProto.setHasParseError(info.isHasParseError());
        parseInfoProto.setHiddenClassWarningNeeded(info.isHiddenClassWarningNeeded());

        if (info.getHiddenClassWarning() != null) parseInfoProto.setHiddenClassWarning(info.getHiddenClassWarning());

        parseInfoProto.setAssemblyAvailable(info.isAssemblyAvailable());

        if (info.getDisassemblerFilename() != null)
            parseInfoProto.setDisassemblerFilename(info.getDisassemblerFilename());
        if (info.getDisassemblerLibraryPath() != null)
            parseInfoProto.setDisassemblerLibraryPath(info.getDisassemblerLibraryPath());

        parseInfoProto.addAllClassLocations(info.getClassLocations());
        parseInfoProto.addAllParseErrors(info.getParseErrors());
        parseInfoProto.addAllLogMessages(info.getLogMessages());
        parseInfoProto.setHeaderLines(info.getHeaderLines());
        parseInfoProto.setClassLoaderLines(info.getClassLoaderLines());
        parseInfoProto.setCompilationLines(info.getCompilationLines());
        parseInfoProto.setAssemblyLines(info.getAssemblyLines());

        for (HeaderLine h : info.getHeader()) {
            parseInfoProto.addHeader(ReportProto.HeaderLine.newBuilder()
                .setNumber(h.lineNumber())
                .setLine(h.line() == null ? "" : h.line())
                .build());
        }

        return parseInfoProto.build();
    }

    static void copyFromProto(ReportProto.ParserInfo parseInfoProto, ParserInfo info) {
        info.setLogFile(parseInfoProto.getLogFile().isEmpty() ? null : parseInfoProto.getLogFile());
        info.setVmCommand(parseInfoProto.getVmCommand().isEmpty() ? null : parseInfoProto.getVmCommand());
        info.setJdkMajorVersion(parseInfoProto.getJdkMajorVersion());
        info.setBaseTimestamp(parseInfoProto.getBaseTimestamp());
        info.getLocatedClasses().addAll(parseInfoProto.getLocatedClassesList());
        info.getModelParseErrors().addAll(parseInfoProto.getModelParseErrorsList());
        info.setHasParseError(parseInfoProto.getHasParseError());
        info.setHiddenClassWarningNeeded(parseInfoProto.getHiddenClassWarningNeeded());
        info.setHiddenClassWarning(parseInfoProto.hasHiddenClassWarning() ? parseInfoProto.getHiddenClassWarning() : null);
        info.setAssemblyAvailable(parseInfoProto.getAssemblyAvailable());
        info.setDisassemblerFilename(parseInfoProto.hasDisassemblerFilename() ? parseInfoProto.getDisassemblerFilename() : null);
        info.setDisassemblerLibraryPath(parseInfoProto.hasDisassemblerLibraryPath() ? parseInfoProto.getDisassemblerLibraryPath() : null);
        info.getClassLocations().addAll(parseInfoProto.getClassLocationsList());
        info.getParseErrors().addAll(parseInfoProto.getParseErrorsList());
        info.getLogMessages().addAll(parseInfoProto.getLogMessagesList());
        info.setHeaderLines(parseInfoProto.getHeaderLines());
        info.setClassLoaderLines(parseInfoProto.getClassLoaderLines());
        info.setCompilationLines(parseInfoProto.getCompilationLines());
        info.setAssemblyLines(parseInfoProto.getAssemblyLines());

        for (ReportProto.HeaderLine h : parseInfoProto.getHeaderList()) {
            info.getHeader().add(new HeaderLine(h.getNumber(), h.getLine()));
        }
    }
}
