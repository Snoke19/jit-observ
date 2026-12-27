package com.observe.domain.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.Extractor;
import com.observe.domain.jitlog.parser.ParsedSession;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class ParserInfoExtractor implements Extractor<ParserInfo> {

    public static final String PARSER_NAME = "JITWatch";
    public static final String PARSER_VERSION = "1.7.0";

    private final ILogParser parser;
    private final ParsedSession session;
    private final IReadOnlyJITDataModel model;

    public ParserInfoExtractor(ParsedSession session) {
        this.parser = session.parser();
        this.session = Objects.requireNonNull(session, "session");
        this.model = Objects.requireNonNull(parser.getModel(), "parser model");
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

    @Override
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
        try {
            info.setHiddenClassWarningNeeded(parser.isHiddenClassWarningNeeded());
            info.setHiddenClassWarning(parser.getHiddenClassWarningMessage());
        } catch (LinkageError ignored) {
            // Optional information; absent on older JITWatch jars.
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

        info.getConfiguredClassLocations().addAll(session.locations().classLocations());
        info.getWarnings().addAll(session.locations().warnings());
        info.getParseErrors().addAll(session.collected().parseErrors());
        info.getWarnings().addAll(session.collected().warnings());
        info.getParserMessages().addAll(session.collected().messages());

        if (info.isHiddenClassWarningNeeded()) {
            String warning = info.getHiddenClassWarning();
            if (warning == null || warning.isBlank()) warning = "Hidden/dynamic class files could not be located.";
            if (!info.getWarnings().contains(warning)) info.getWarnings().add(warning);
        }
        return info;
    }
}
