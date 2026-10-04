package com.observe.workspace.session;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class SessionIds {

    private static final int HASH_CHARS = 8;
    private static final HexFormat HEX = HexFormat.of();

    private SessionIds() {
    }

    public static String of(Path file, String filename) throws IOException {
        return build(filename, digest(file));
    }

    public static String slug(String filename) {
        String base = (filename == null || filename.isBlank()) ? "log" : filename;
        String cleaned = base.replaceAll("[^A-Za-z0-9]+", "-").toLowerCase();

        cleaned = cleaned.replaceAll("^-+|-+$", "");
        return "s-" + (cleaned.isEmpty() ? "log" : cleaned);
    }

    private static String build(String filename, String hash) {
        return slug(filename) + "-" + hash;
    }

    private static String digest(Path file) throws IOException {
        MessageDigest md;

        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }

        byte[] buffer = new byte[64 * 1024];
        try (InputStream in = Files.newInputStream(file)) {
            for (int read; (read = in.read(buffer)) != -1; ) {
                md.update(buffer, 0, read);
            }
        }

        return HEX.formatHex(md.digest(), 0, HASH_CHARS / 2);
    }
}
