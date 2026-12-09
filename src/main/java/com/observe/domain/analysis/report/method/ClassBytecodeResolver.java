package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.observe.domain.analysis.JitWatchBytecodeCheck;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Resolves whether a class's bytecode is available and, if so, fetches it.
 * Owns the filesystem/jar scanning and caching that bytecode lookup requires —
 * concerns unrelated to mapping JITWatch tags into our DTOs.
 */
@Slf4j
public final class ClassBytecodeResolver {

    private static final String CLASS_EXTENSION = ".class";

    private final IReadOnlyJITDataModel model;
    private final List<String> classLocations;
    private final Map<String, Boolean> classLocationCache = new HashMap<>();
    private final Map<String, Set<String>> archiveClassEntries = new HashMap<>();

    public ClassBytecodeResolver(IReadOnlyJITDataModel model, List<String> classLocations) {
        this.model = Objects.requireNonNull(model, "model");
        this.classLocations = classLocations == null ? List.of() : classLocations;
    }

    public MemberBytecode resolve(IMetaMember member, String classSignature) {
        if (!isInClassLocations(classSignature)) return null;

        JitWatchBytecodeCheck.Result result = JitWatchBytecodeCheck.lookup(model, member, classLocations);

        if (result.isAvailable()) return result.bytecode();

        log.debug("No bytecode for {}.{}: {}", classSignature, member.getMemberName(), result.status());
        return null;
    }

    /**
     * JITWatch can load any class the parser saw, including JDK classes. Only
     * classes present in the configured or parsed class locations are worth
     * decoding; javap for every JDK class would make uploads needlessly slow.
     * A location can be a directory or a jar.
     */
    private boolean isInClassLocations(String className) {
        if (className == null || classLocations.isEmpty()) return false;

        return classLocationCache.computeIfAbsent(className, this::classFileExists);
    }

    private boolean classFileExists(String className) {
        String relativePath = className.replace('.', '/') + ".class";

        for (String location : classLocations) {
            File file = new File(location);

            if (file.isDirectory()) {
                if (new File(file, relativePath).isFile()) {
                    return true;
                }
            } else if (file.isFile() && archiveClassEntries(file).contains(relativePath)) {
                return true;
            }
        }

        return false;
    }

    private Set<String> archiveClassEntries(File archive) {
        return archiveClassEntries.computeIfAbsent(archive.getPath(), path -> {
            Set<String> entries = new HashSet<>();

            try (ZipFile zip = new ZipFile(archive)) {
                Enumeration<? extends ZipEntry> iterator = zip.entries();

                while (iterator.hasMoreElements()) {
                    String entry = iterator.nextElement().getName();

                    if (entry.endsWith(CLASS_EXTENSION)) {
                        entries.add(entry);
                    }
                }
            } catch (IOException e) {
                log.warn("Could not read class entries from {}: {}", archive, e.getMessage());
            }

            return entries;
        });
    }
}
