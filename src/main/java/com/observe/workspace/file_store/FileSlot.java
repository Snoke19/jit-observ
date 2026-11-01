package com.observe.workspace.file_store;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public sealed interface FileSlot permits FileSlot.Single, FileSlot.Multi {

    String key();

    Single REPORT = new Single("report", "report.ser");

    Multi ATTACHMENTS = new Multi(
        "attachments",
        "attachments",
        Set.of(".log", ".jfr", ".txt", ".gz", ".zip")
    );

    record Single(String key, String filename) implements FileSlot {
        public Single {
            Objects.requireNonNull(key, "key must not be null");
            Objects.requireNonNull(filename, "filename must not be null");
            if (filename.isBlank()) throw new IllegalArgumentException("filename must not be blank");
        }
    }

    record Multi(String key, String subdirectory, Set<String> allowedExtensions) implements FileSlot {
        public Multi {
            Objects.requireNonNull(key, "key must not be null");
            Objects.requireNonNull(subdirectory, "subdirectory must not be null");
            if (subdirectory.isBlank()) throw new IllegalArgumentException("subdirectory must not be blank");
            allowedExtensions = Set.copyOf(allowedExtensions);
        }

        public void validateFilename(String filename) {
            String lower = filename.toLowerCase(Locale.ROOT);
            boolean accepted = allowedExtensions.stream().anyMatch(lower::endsWith);
            if (!accepted) {
                throw new IllegalArgumentException("Slot '" + key + "' does not accept \"" + filename + "\". " + "Allowed extensions: " + allowedExtensions);
            }
        }
    }
}