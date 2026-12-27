package com.observe.domain.jitlog.extract.methods;

import com.chrisnewland.jitwatch.loader.BytecodeLoader;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.bytecode.ClassBC;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.observe.domain.jitlog.parser.execution.JitWatchProcessLock;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.zip.ZipFile;

/**
 * Resolves whether a class's bytecode is available and, if so, fetches it.
 * Owns the filesystem/jar scanning and caching that bytecode lookup requires —
 * concerns unrelated to mapping JITWatch tags into our DTOs. Only the
 * {@link BytecodeLoader#fetchBytecodeForClass} call itself takes the shared
 * JITWatch lock; scanning and caching stay outside it.
 */
@Slf4j
public final class ClassBytecodeResolver {

    private static final String CLASS_EXTENSION = ".class";

    private final List<String> classLocations;
    private final Map<String, Boolean> classLocationCache = new HashMap<>();
    private final Map<String, Set<String>> archiveClassEntries = new HashMap<>();
    private String currentClass;
    private ClassBC currentBytecode;

    public ClassBytecodeResolver(List<String> classLocations) {
        this.classLocations = classLocations == null ? List.of() : List.copyOf(classLocations);
    }

    private static List<String> candidateRelativePaths(String className) {
        int slash = className.indexOf('/');

        if (slash <= 0) {
            return List.of(className.replace('.', '/') + CLASS_EXTENSION);
        }

        String base = className.substring(0, slash).replace('.', '/');
        String suffix = className.substring(slash + 1);
        if (suffix.isEmpty()) {
            return List.of(base + CLASS_EXTENSION);
        }

        return List.of(
            base + CLASS_EXTENSION,
            base + "." + suffix + CLASS_EXTENSION
        );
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

    public MemberBytecode resolve(IMetaMember member, String classSignature) {
        if (member == null || !isInClassLocations(classSignature)) return null;

        if (!classSignature.equals(currentClass)) {
            currentClass = classSignature;
            currentBytecode = null;
            try {
                currentBytecode = JitWatchProcessLock.call(
                    () -> BytecodeLoader.fetchBytecodeForClass(classLocations, classSignature, true));
            } catch (RuntimeException e) {
                log.warn("Could not read bytecode for {}", classSignature, e);
            }
        }
        ClassBC classBytecode = currentBytecode;

        if (classBytecode == null) {
            log.debug("No bytecode for {}: CLASS_BYTECODE_UNAVAILABLE", classSignature);
            return null;
        }

        MemberBytecode bytecode;
        try {
            bytecode = classBytecode.getMemberBytecode(member);
        } catch (RuntimeException e) {
            log.warn("Could not resolve bytecode for {}", classSignature, e);
            return null;
        }

        if (bytecode == null) {
            log.debug("No bytecode for {}.{}: MEMBER_NOT_FOUND", classSignature, member.getMemberName());
        }

        return bytecode;
    }

    private boolean classFileExists(String className) {
        List<String> relativePaths = candidateRelativePaths(className);

        for (String location : classLocations) {
            File file = new File(location);

            if (file.isDirectory()) {
                for (String relativePath : relativePaths) {
                    if (new File(file, relativePath).isFile()) {
                        return true;
                    }
                }
            } else if (file.isFile()) {
                Set<String> entries = archiveClassEntries(file);
                for (String relativePath : relativePaths) {
                    if (entries.contains(relativePath)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private Set<String> archiveClassEntries(File archive) {
        return archiveClassEntries.computeIfAbsent(archive.getPath(), path -> {
            Set<String> entries = new HashSet<>();

            try (ZipFile zip = new ZipFile(archive)) {
                var iterator = zip.entries();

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
