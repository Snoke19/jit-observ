package com.observe.domain.jitlog.extract;

import java.util.*;

public record VmProperties(String javaVmSpecificationName,
                           String javaVmVersion,
                           String javaVmName,
                           String jdkDebug,
                           String sunBootLibraryPath,
                           String javaLibraryPath,
                           String javaHome,
                           String javaClassPath,
                           String jdkBootClassPathAppend,
                           String javaVmInfo,
                           String javaVmSpecificationVendor,
                           String javaVmSpecificationVersion,
                           String javaVmVendor,
                           String jdkInvokeLambdaMetafactoryDumpProxyClassFiles,
                           String jdkInvokeMethodHandleDumpClassFiles,
                           String jdkInternalLambdaDumpProxyClasses,
                           String fileEncoding,
                           String sunJavaCommand,
                           String sunJavaLauncher) {

    static VmProperties fromRawText(String rawText) {
        Map<String, String> raw = parseLines(rawText);

        return new VmProperties(
            raw.get("java.vm.specification.name"),
            raw.get("java.vm.version"),
            raw.get("java.vm.name"),
            raw.get("jdk.debug"),
            raw.get("sun.boot.library.path"),
            raw.get("java.library.path"),
            raw.get("java.home"),
            raw.get("java.class.path"),
            raw.get("jdk.boot.class.path.append"),
            raw.get("java.vm.info"),
            raw.get("java.vm.specification.vendor"),
            raw.get("java.vm.specification.version"),
            raw.get("java.vm.vendor"),
            raw.get("jdk.invoke.LambdaMetafactory.dumpProxyClassFiles"),
            raw.get("jdk.invoke.MethodHandle.dumpClassFiles"),
            raw.get("jdk.internal.lambda.dumpProxyClasses"),
            raw.get("file.encoding"),
            raw.get("sun.java.command"),
            raw.get("sun.java.launcher")
        );
    }

    private static Map<String, String> parseLines(String rawText) {
        Map<String, String> result = new HashMap<>();
        if (rawText == null) {
            return result;
        }

        for (String line : rawText.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int separatorIndex = trimmed.indexOf('=');
            if (separatorIndex > 0) {
                result.putIfAbsent(trimmed.substring(0, separatorIndex).trim(), trimmed.substring(separatorIndex + 1).trim());
            }
        }
        return result;
    }

    private static String detectSeparator(String value) {
        if (value.indexOf(';') >= 0) {
            return ";";
        }
        return ":";
    }

    private static void splitPath(String value, String separator, Set<String> entries) {
        int start = 0;
        int i = 0;
        while (i <= value.length() - separator.length()) {
            if (value.startsWith(separator, i)
                && !(":".equals(separator) && isWindowsDriveColon(value, i))) {
                addEntry(value.substring(start, i), entries);
                i += separator.length();
                start = i;
            } else {
                i++;
            }
        }
        addEntry(value.substring(start), entries);
    }

    private static boolean isWindowsDriveColon(String value, int index) {
        if (index + 1 >= value.length()) {
            return false;
        }
        char next = value.charAt(index + 1);
        if (next != '\\' && next != '/') {
            return false;
        }
        if (index == 1) {
            return Character.isLetter(value.charAt(0));
        }
        return index >= 2
            && Character.isLetter(value.charAt(index - 1))
            && value.charAt(index - 2) == ':';
    }

    private static void addEntry(String rawEntry, Set<String> entries) {
        String entry = rawEntry.trim();
        if (!entry.isEmpty()) {
            entries.add(entry);
        }
    }

    /**
     * Splits {@link #javaClassPath()} into individual entries.
     * Handles both {@code ;}-separated (Windows) and {@code :}-separated (Unix)
     * class paths, and does not split on a ':' that is part of a Windows drive
     * prefix ({@code C:\} or {@code C:/}).
     */
    public Set<String> classPathEntries() {
        Set<String> entries = new LinkedHashSet<>();
        if (javaClassPath != null) {
            splitPath(javaClassPath, detectSeparator(javaClassPath), entries);
        }
        return Collections.unmodifiableSet(entries);
    }
}