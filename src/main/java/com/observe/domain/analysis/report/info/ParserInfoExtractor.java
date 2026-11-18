
package com.observe.domain.analysis.report.info;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.configuration.SessionParserConfigurer;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Builds the ParserInfo piece of the report: everything about the parse itself
 * (main class, JVM version, classpath, split-log line counts, warnings) plus
 * model-level scalars (JDK version, base timestamp, end-of-log tag, registered
 * classes).
 *
 * <p>The raw log header is deliberately not copied into the report: its
 * {@code <args>} and {@code <properties>} content carries the producer's JVM
 * arguments, system properties and filesystem paths. Only the safe facts this
 * page needs are extracted from it here ({@code <vm_version><release>} and the
 * {@code java.class.path} fallback).</p>
 *
 * <p>The model is encapsulated, so this builder writes through the ParserInfo
 * setters and mutates the final list fields through their getters.</p>
 */
public class ParserInfoExtractor {

    public static final String PARSER_NAME = "JITWatch";
    public static final String PARSER_VERSION = "1.7.0";

    private final ILogParser parser;
    private final LogFormat logFormat;
    private final IReadOnlyJITDataModel model;

    public ParserInfoExtractor(ILogParser parser, LogFormat logFormat) {
        this.parser = Objects.requireNonNull(parser, "parser");
        this.model = Objects.requireNonNull(parser.getModel(), "parser model");
        this.logFormat = Objects.requireNonNull(logFormat, "logFormat");
    }

    private static int size(List<?> list) {
        return list == null ? 0 : list.size();
    }

    private void collectModelClasses(List<String> target, PackageManager packageManager) {
        if (packageManager == null || packageManager.getRootPackages() == null) return;

        for (MetaPackage root : packageManager.getRootPackages()) {
            collectFromPackage(target, root);
        }

        Collections.sort(target);
    }

    private void collectFromPackage(List<String> target, MetaPackage metaPackage) {
        if (metaPackage == null) return;

        List<MetaClass> classes = metaPackage.getPackageClasses();

        if (classes != null) {
            for (MetaClass mc : classes) {
                if (mc != null && mc.getFullyQualifiedName() != null) {
                    target.add(mc.getFullyQualifiedName());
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

    /**
     * @param logFilePath         display name of the parsed log, recorded on the piece
     *                            (never a server-local path; may be null when unknown)
     * @param configuredLocations server-side class/source locations the parser was
     *                            configured with for this parse (may be null when unknown)
     * @param collected           diagnostics collected from the parse-time listeners
     *                            (may be null when unknown)
     */
    public ParserInfo buildParserInfo(String logFilePath,
                                      SessionParserConfigurer.ResolvedLocations configuredLocations,
                                      ParseCollector collected) {
        ParserInfo info = new ParserInfo();
        info.setLogFile(logFilePath);
        info.setMainClass(parser.getVMCommand());
        info.setHasParseError(parser.hasParseError());
        info.setJdkMajorVersion(model.getJDKMajorVersion());
        info.setBaseTimestamp(model.getBaseTimestamp());
        info.setParseCompleted(model.getEndOfLogTag() != null);
        info.setParserName(PARSER_NAME);
        info.setParserVersion(PARSER_VERSION);
        info.setLogFormat(logFormat.displayName());
        try {
            info.setHiddenClassWarningNeeded(parser.isHiddenClassWarningNeeded());
            info.setHiddenClassWarning(parser.getHiddenClassWarningMessage());
        } catch (LinkageError ignored) {
            // Optional information. These are default interface methods, so against
            // an older JITWatch jar the call fails with NoSuchMethodError.
        }

        ParsedClasspath classpath = parser.getParsedClasspath();
        if (classpath != null && classpath.getClassLocations() != null) {
            info.getLoggedClassLocations().addAll(classpath.getClassLocations());
        }

        SplitLog splitLog = parser.getSplitLog();
        if (splitLog != null) {
            info.setHeaderLines(size(splitLog.getHeaderLines()));
            info.setClassLoaderLines(size(splitLog.getClassLoaderLines()));
            info.setCompilationLines(size(splitLog.getCompilationLines()));
            info.setAssemblyLines(size(splitLog.getAssemblyLines()));

            if (info.getLoggedClassLocations().isEmpty()) {
                info.getLoggedClassLocations().addAll(HotSpotHeaderExtractor.extractHeaderClasspath(splitLog.getHeaderLines()));
            }

            if (info.getVmVersion() == null) {
                info.setVmVersion(HotSpotHeaderExtractor.extractVmVersion(splitLog.getHeaderLines()));
            }
        }

        collectModelClasses(info.getModelClasses(), model.getPackageManager());

        if (configuredLocations != null) {
            info.getConfiguredClassLocations().addAll(configuredLocations.classLocations());
            info.getConfiguredSourceLocations().addAll(configuredLocations.sourceLocations());
            info.getConfigurationWarnings().addAll(configuredLocations.warnings());
        }

        if (collected != null) {
            info.getParseErrors().addAll(collected.parseErrors());
            info.getParserWarnings().addAll(collected.warnings());
            info.getParserMessages().addAll(collected.messages());
        }

        return info;
    }
}
