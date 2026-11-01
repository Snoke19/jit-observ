package com.observe.util;

public class FileUtil {

    public static final int MAX_UPLOAD_FILENAME_LENGTH = 255;

    public static String validateFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        if (filename.length() > MAX_UPLOAD_FILENAME_LENGTH) {
            throw new IllegalArgumentException(
                "log filename must be at most " + MAX_UPLOAD_FILENAME_LENGTH + " characters");
        }
        return filename;
    }
}
