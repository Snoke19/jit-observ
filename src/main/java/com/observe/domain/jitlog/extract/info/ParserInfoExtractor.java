package com.observe.domain.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.analysis.ClasspathInfo;
import com.observe.domain.jitlog.analysis.ParseDiagnostics;
import com.observe.domain.jitlog.analysis.SessionMetadata;
import com.observe.domain.jitlog.extract.JvmLogHeaderReader;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class ParserInfoExtractor {

    public static final String PARSER_NAME = "JITWatch";
    public static final String PARSER_VERSION = "1.7.0";

    private final Path logFile;
    private final ILogParser parser;
    private final IReadOnlyJITDataModel model;
    private final SessionMetadata session;
    private final ClasspathInfo classpath;
    private final ParseDiagnostics diagnostics;

    public ParserInfoExtractor(Path logFile,
                               ILogParser parser,
                               SessionMetadata session,
                               ClasspathInfo classpath,
                               ParseDiagnostics diagnostics) {
        this.logFile = Objects.requireNonNull(logFile, "logFile");
        this.parser = Objects.requireNonNull(parser, "parser");
        this.model = Objects.requireNonNull(parser.getModel(), "parser model");
        this.session = Objects.requireNonNull(session, "session");
        this.classpath = Objects.requireNonNull(classpath, "classpath");
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
    }

    private static int size(List<?> list) {
        return list == null ? 0 : list.size();
    }

    private static void collectModelClasses(List<String> target, PackageManager packageManager) {
        if (packageManager == null || packageManager.getRootPackages() == null) return;

        for (MetaPackage root : packageManager.getRootPackages()) {
            collectFromPackage(target, root);
        }

        Collections.sort(target);
    }

    private static void collectFromPackage(List<String> target, MetaPackage metaPackage) {
        if (metaPackage == null) return;

        List<MetaClass> classes = metaPackage.getPackageClasses();

        if (classes != null) {
            for (MetaClass metaClass : classes) {
                if (metaClass != null && metaClass.getFullyQualifiedName() != null) {
                    target.add(metaClass.getFullyQualifiedName());
                }
            }
        }

        List<MetaPackage> children = metaPackage.getChildPackages();
        if (children != null) {
            for (MetaPackage child : children) {
                collectFromPackage(target, child);
            }
        }
    }

    public ParserInfo extract() {
        ParserInfo info = new ParserInfo();
        info.setLogFile(session.logDisplayName());
        info.setMainClass(parser.getVMCommand());
        info.setHasParseError(parser.hasParseError());
        info.setJdkMajorVersion(model.getJDKMajorVersion());
        info.setBaseTimestamp(model.getBaseTimestamp());
        info.setParseCompleted(model.getEndOfLogTag() != null);
        info.setParserName(PARSER_NAME);
        info.setParserVersion(PARSER_VERSION);
        info.setLogFormat(session.format().displayName());
        info.setHiddenClassWarningNeeded(parser.isHiddenClassWarningNeeded());
        info.setHiddenClassWarning(parser.getHiddenClassWarningMessage());

        ParsedClasspath parsedClasspath = parser.getParsedClasspath();
        if (parsedClasspath != null && parsedClasspath.getClassLocations() != null) {
            info.getLoggedClassLocations().addAll(parsedClasspath.getClassLocations());
        }

        SplitLog splitLog = parser.getSplitLog();
        List<NumberedLine> headerLines = splitLog == null || splitLog.getHeaderLines() == null ? List.of() : splitLog.getHeaderLines();
        info.setHeaderLines(headerLines.size());
        info.setClassLoaderLines(size(splitLog == null ? null : splitLog.getClassLoaderLines()));
        info.setCompilationLines(size(splitLog == null ? null : splitLog.getCompilationLines()));
        info.setAssemblyLines(size(splitLog == null ? null : splitLog.getAssemblyLines()));

        JvmLogHeaderReader.JvmLogHeader jvmLogHeader = readJvmLogHeader(info);

        if (info.getLoggedClassLocations().isEmpty() && jvmLogHeader != null && jvmLogHeader.vmArguments() != null) {
            info.getLoggedClassLocations().addAll(jvmLogHeader.vmArguments().properties().classPathEntries());
        }
        if (info.getVmVersion() == null && jvmLogHeader != null && jvmLogHeader.vmVersion() != null) {
            JvmLogHeaderReader.VmVersion vmVersion = jvmLogHeader.vmVersion();
            info.setVmVersion(vmVersion.name() + " (" + vmVersion.release() + ")");
        }

        collectModelClasses(info.getModelClasses(), model.getPackageManager());

        info.getConfiguredClassLocations().addAll(classpath.classLocations());
        info.getWarnings().addAll(classpath.warnings());
        info.getParseErrors().addAll(diagnostics.parseErrors());
        info.getWarnings().addAll(diagnostics.warnings());
        info.getParserMessages().addAll(diagnostics.messages());

        if (info.isHiddenClassWarningNeeded()) {
            String warning = info.getHiddenClassWarning();
            if (warning == null || warning.isBlank()) warning = "Hidden/dynamic class files could not be located.";
            if (!info.getWarnings().contains(warning)) info.getWarnings().add(warning);
        }
        return info;
    }

    private JvmLogHeaderReader.JvmLogHeader readJvmLogHeader(ParserInfo info) {
        try {
            return JvmLogHeaderReader.readHeader(logFile).orElse(null);
        } catch (IOException | XMLStreamException e) {
            info.getWarnings().add("Could not read JVM log header (" + session.logDisplayName() + "): " + e.getMessage());
            return null;
        }
    }
}
