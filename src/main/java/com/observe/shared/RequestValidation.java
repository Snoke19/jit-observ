package com.observe.shared;

import com.observe.exception.UploadFileException;
import io.javalin.http.UploadedFile;

import java.util.UUID;

public class RequestValidation {

    private static final int MAX_SESSION_NAME_SIZE = 100;
    private static final int MAX_UPLOAD_FILENAME_LENGTH = 255;

    public static String validateSessionName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("session name must not be blank");
        }

        if (name.length() > MAX_SESSION_NAME_SIZE) {
            throw new IllegalArgumentException("session name must be at most " + MAX_SESSION_NAME_SIZE + " characters");
        }

        return name;
    }

    public static UploadedFile validatedFile(UploadedFile file) {
        if (file == null) {
            throw new UploadFileException("Missing 'log' file part");
        }

        return file;
    }

    public static String validateFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }

        if (filename.length() > MAX_UPLOAD_FILENAME_LENGTH) {
            throw new IllegalArgumentException("log filename must be at most " + MAX_UPLOAD_FILENAME_LENGTH + " characters");
        }
        if (filename.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("log filename must not contain control characters");
        }

        return filename;
    }

    public static String validateId(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }

        try {
            UUID uuid = UUID.fromString(id);
            String canonicalId = uuid.toString();
            if (!canonicalId.equalsIgnoreCase(id)) {
                throw new IllegalArgumentException("id has wrong format");
            }
            return canonicalId;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("id has wrong format");
        }
    }
}
