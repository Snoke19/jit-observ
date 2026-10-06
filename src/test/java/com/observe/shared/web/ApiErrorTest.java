package com.observe.shared.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ApiError contract")
class ApiErrorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void test_serializes_to_exactly_code_and_message() throws Exception {
        ApiError error = ApiError.of(ApiErrorCode.SESSION_NOT_FOUND, "No such session");

        @SuppressWarnings("unchecked")
        Map<String, Object> body = mapper.readValue(mapper.writeValueAsString(error), Map.class);

        assertThat(body).containsExactlyInAnyOrderEntriesOf(
            Map.of("code", "SESSION_NOT_FOUND", "message", "No such session"));
    }

    @Test
    void test_null_message_falls_back_without_leaking() throws Exception {
        ApiError error = ApiError.of(ApiErrorCode.INTERNAL_ERROR, null);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = mapper.readValue(mapper.writeValueAsString(error), Map.class);

        assertThat(body).containsExactlyInAnyOrderEntriesOf(
            Map.of("code", "INTERNAL_ERROR", "message", "Unknown error"));
    }

    @Test
    void test_recommended_codes_are_frozen() {
        assertThat(ApiErrorCode.values()).contains(
            ApiErrorCode.WORKSPACE_NOT_FOUND,
            ApiErrorCode.SESSION_NOT_FOUND,
            ApiErrorCode.SESSION_NOT_PENDING,
            ApiErrorCode.INVALID_REQUEST,
            ApiErrorCode.INVALID_LOG,
            ApiErrorCode.REPORT_READ_FAILED,
            ApiErrorCode.STORAGE_ERROR,
            ApiErrorCode.WORKSPACE_NAME_CONFLICT);
    }
}
