package com.observe.infrastructure.jitlog.extract;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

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

    /**
     * Splits {@link #javaClassPath()} into individual entries.
     * Handles both {@code ;}-separated (Windows) and {@code :}-separated (Unix)
     * class paths, and does not split on a ':' that is part of a Windows drive
     * prefix ({@code C:\} or {@code C:/}).
     */
    public Set<String> classPathEntries() {
        return JvmClassPathEntries.classPathEntries(javaClassPath);
    }
}