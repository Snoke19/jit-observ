package com.observe.session.file_store.internal;

import com.observe.session.file_store.FileSlot;

import java.nio.file.Path;

public record SessionPathResolver(Path root) {

    public SessionPathResolver {
        root = root.toAbsolutePath().normalize();
    }

    public Path sessionDir(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Session ID must not be null or blank");
        }

        if (sessionId.contains("/") || sessionId.contains("\\")) {
            throw new IllegalArgumentException("Session ID must not contain path separators: " + sessionId);
        }

        Path dir = root.resolve(sessionId).normalize();

        if (dir.equals(root) || !dir.startsWith(root)) {
            throw new IllegalArgumentException("Session ID resolves outside root: " + sessionId);
        }

        return dir;
    }

    public Path slotFile(String sessionId, FileSlot slot) {
        return sessionDir(sessionId).resolve(slot.filename());
    }

    public String relativePath(String sessionId, FileSlot slot) {
        return root.relativize(slotFile(sessionId, slot)).toString();
    }
}