package com.observe.shared.web;

import java.util.Objects;

/**
 * Public HTTP error body: {@code {"code": "...", "message": "..."}}.
 *
 * <p>Serialized by Jackson from these accessors, so the wire shape is exactly
 * {@code code} plus {@code message} and nothing else.
 */
public record ApiError(ApiErrorCode code, String message) {

    public ApiError(ApiErrorCode code, String message) {
        this.code = Objects.requireNonNull(code, "code");
        this.message = message == null ? "Unknown error" : message;
    }

    public static ApiError of(ApiErrorCode code, String message) {
        return new ApiError(code, message);
    }
}
