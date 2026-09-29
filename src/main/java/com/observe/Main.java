package com.observe;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITDataModel;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser;

import java.io.File;
import java.util.List;

public class Main {

    public static void main(String[] args) {

        File logFile = new File("hotspot.log");

        if (!logFile.exists()) {
            System.err.println("Log file not found: " + logFile.getAbsolutePath());
            return;
        }

        System.out.println("Parsing: " + logFile.getAbsolutePath());

        IJITListener listener = new IJITListener() {

            @Override
            public void handleLogEntry(String s) {
            }

            @Override
            public void handleErrorEntry(String s) {
            }

            @Override
            public void handleReadStart() {
            }

            @Override
            public void handleReadComplete() {
            }

            @Override
            public void handleJITEvent(JITEvent event) {
            }
        };

        ILogParseErrorListener errorListener = (s, s1) -> {
            System.err.println("JITWatch parse error:");
            System.err.println(s + " --- " + s1);
        };

        ILogParser parser = new HotSpotLogParser(listener);

        try {
            parser.processLogFile(logFile, errorListener);

            JITDataModel model = parser.getModel();

            System.out.println("Parsing complete.");

            JitReportBuilder builder = new JitReportBuilder(model);
            List<JitReport.MethodProfile> profiles = builder.buildAll();

            System.out.println("Methods found: " + profiles.size());

            for (JitReport.MethodProfile profile : profiles) {
                System.out.println();
                System.out.println("======================================");

                System.out.println("Method: " + profile.fullyQualifiedName);
                System.out.println("Compiled: " + profile.isCompiled);
                System.out.println("Compilations: " + profile.totalCompilations);
                System.out.println("C1: " + profile.c1Count);
                System.out.println("C2: " + profile.c2Count);
                System.out.println("Total compile time: " + profile.totalCompileTimeMs);
                System.out.println("Inlining decisions: " + profile.inliningDecisions.size());
                System.out.println("Virtual call sites: " + profile.virtualCallSites.size());
                System.out.println("Deoptimizations: " + profile.deoptimizations.size());
            }

        } catch (Exception e) {
            System.err.println("Failed to parse JIT log");
            e.printStackTrace();
        }
    }
}