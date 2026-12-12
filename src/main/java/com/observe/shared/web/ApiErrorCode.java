package com.observe.shared.web;

/**
 * Stable machine-readable error codes for the public HTTP API (P1.1).
 *
 * <p>The {@code code} is the frontend's classification key: it is frozen and
 * never parsed out of the human-readable {@code message}, which may change
 * freely. Internal failure details never become codes or messages.
 */
public enum ApiErrorCode {

    WORKSPACE_NOT_FOUND,
    SESSION_NOT_FOUND,
    SESSION_NOT_PENDING,
    INVALID_REQUEST,
    PAYLOAD_TOO_LARGE,
    INVALID_LOG,
    METHOD_NOT_FOUND,
    REPORT_READ_FAILED,
    STORAGE_ERROR,
    WORKSPACE_NAME_CONFLICT,
    INTERNAL_ERROR
}
