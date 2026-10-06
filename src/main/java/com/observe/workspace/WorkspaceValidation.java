package com.observe.workspace;

/**
 * Deterministic input rules for workspace fields (P1.2), shared by create and
 * update so both endpoints accept exactly the same input.
 *
 * <ul>
 *   <li>name: trimmed; blank rejected; at most {@link #MAX_NAME_LENGTH} characters;</li>
 *   <li>description: optional (null stays null); stored verbatim otherwise;
 *       at most {@link #MAX_DESCRIPTION_LENGTH} characters.</li>
 * </ul>
 *
 * <p>Violations throw {@link IllegalArgumentException}, which the API maps to
 * {@code 400 INVALID_REQUEST}. Uniqueness stays exact-match on the trimmed
 * name (no case folding): {@code "a"} and {@code " A"} collide.
 */
public final class WorkspaceValidation {

    public static final int MAX_NAME_LENGTH = 128;
    public static final int MAX_DESCRIPTION_LENGTH = 1024;

    private WorkspaceValidation() {
    }

    public static String requireName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Workspace 'name' is required");
        }
        String name = raw.trim();
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                "Workspace 'name' must be at most " + MAX_NAME_LENGTH + " characters");
        }
        return name;
    }

    public static void checkDescription(String description) {
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException(
                "Workspace 'description' must be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
    }
}
