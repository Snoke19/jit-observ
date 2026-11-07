package com.observe.domain.workspace.validation;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkspaceValidation {

    public static final int MAX_NAME_LENGTH = 128;
    public static final int MAX_DESCRIPTION_LENGTH = 1024;

    public static String requireName(String raw) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Workspace 'name' is required");

        String name = raw.trim();
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Workspace 'name' must be at most " + MAX_NAME_LENGTH + " characters");
        }

        return name;
    }

    public static void checkDescription(String description) {
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("Workspace 'description' must be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
    }
}
