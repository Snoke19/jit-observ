package com.observe.infrastructure.jitlog.extract.methods;

import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

@Slf4j
final class ClassLocationIndex {

    private static final String CLASS_EXTENSION = ".class";
    private final List<String> classLocations;
    private final Map<String, Boolean> classLocationCache = new HashMap<>();
    private final Map<String, Set<String>> archiveClassEntries = new HashMap<>();
    private final List<String> warnings = new ArrayList<>();

    ClassLocationIndex(List<String> classLocations) {
        this.classLocations = classLocations;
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

    boolean contains(String className) {
        if (className == null || classLocations.isEmpty()) return false;
        return classLocationCache.computeIfAbsent(className, this::classFileExists);
    }

    private boolean classFileExists(String className) {
        List<String> relativePaths = candidateRelativePaths(className);
        return classLocations.stream()
            .map(File::new)
            .anyMatch(location -> containsClass(location, relativePaths));
    }

    private boolean containsClass(File location, List<String> relativePaths) {
        if (location.isDirectory()) return containsInDirectory(location, relativePaths);
        if (location.isFile()) return containsInArchive(location, relativePaths);

        return false;
    }

    private boolean containsInDirectory(File directory, List<String> relativePaths) {
        return relativePaths.stream()
            .anyMatch(path -> new File(directory, path).isFile());
    }

    private boolean containsInArchive(File archive, List<String> relativePaths) {
        Set<String> entries = archiveClassEntries(archive);
        return relativePaths.stream().anyMatch(entries::contains);
    }

    private Set<String> archiveClassEntries(File archive) {
        return archiveClassEntries.computeIfAbsent(archive.getPath(), ignored -> readClassEntries(archive));
    }

    List<String> warnings() {
        return List.copyOf(warnings);
    }

    private Set<String> readClassEntries(File archive) {
        Set<String> entries = new HashSet<>();

        try (ZipFile zip = new ZipFile(archive)) {
            zip.stream()
                .map(ZipEntry::getName)
                .filter(name -> name.endsWith(CLASS_EXTENSION))
                .forEach(entries::add);
        } catch (IOException e) {
            log.error("Could not read class entries from {}", archive, e);
            warnings.add("Could not read bytecode archive " + archive + ": " + e.getMessage());
        }

        return entries;
    }
}
