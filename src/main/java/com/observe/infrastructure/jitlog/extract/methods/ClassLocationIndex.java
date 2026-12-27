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

        for (String location : classLocations) {
            if (containsClass(new File(location), relativePaths)) return true;
        }

        return false;
    }

    private boolean containsClass(File location, List<String> relativePaths) {
        if (location.isDirectory()) {
            return relativePaths.stream().anyMatch(path -> new File(location, path).isFile());
        }
        if (!location.isFile()) return false;

        Set<String> entries = archiveClassEntries(location);
        return relativePaths.stream().anyMatch(entries::contains);
    }

    private Set<String> archiveClassEntries(File archive) {
        return archiveClassEntries.computeIfAbsent(archive.getPath(), ignored -> readClassEntries(archive));
    }

    private Set<String> readClassEntries(File archive) {
        Set<String> entries = new HashSet<>();

        try (ZipFile zip = new ZipFile(archive)) {
            zip.stream()
                .map(ZipEntry::getName)
                .filter(name -> name.endsWith(CLASS_EXTENSION))
                .forEach(entries::add);
        } catch (IOException e) {
            log.error("Could not read class entries from {}: {}", archive, e.getMessage());
        }

        return entries;
    }
}
