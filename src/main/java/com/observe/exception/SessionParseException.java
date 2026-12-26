package com.observe.exception;

/**
 * Thrown when a session's log cannot be parsed or its request cannot be
 * honored. {@link #kind()} tells the caller *why*, so SessionService can
 * decide how to respond without inspecting the cause chain or the message
 * text. The message is always safe to show to the client — throwers in the
 * jitlog package are responsible for never including server-side paths in
 * it; see the comment on {@code ParserConfigurer}/{@code JitLogParseRunner}
 * for how that's enforced.
 */
public class SessionParseException extends Exception {

    private final Kind kind;

    public SessionParseException(Kind kind, String message) {
        super(message);
        this.kind = java.util.Objects.requireNonNull(kind, "kind");
    }

    public SessionParseException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = java.util.Objects.requireNonNull(kind, "kind");
    }

    public Kind kind() {
        return kind;
    }

    public enum Kind {
        /**
         * The request itself was invalid: unsupported log format, a bad project directory, etc.
         */
        INVALID_INPUT,
        /**
         * Reading or writing the staged log file failed for reasons unrelated to its content.
         */
        STORAGE_ERROR,
        /**
         * JITWatch rejected or failed on the log's actual content.
         */
        PARSE_FAILURE
    }
}