package com.observe.server;

import java.util.Arrays;
import java.util.List;

public final class CorsOrigins {

    private static final String PROPERTY = "jit.observ.cors.allowed-origins";
    private static final String ENV = "JIT_OBSERV_CORS_ALLOWED_ORIGINS";
    private static final List<String> DEFAULTS =
        List.of("http://localhost:5173", "http://127.0.0.1:5173");

    private CorsOrigins() {
    }

    public static List<String> resolve() {
        String configured = System.getProperty(PROPERTY);
        if (configured == null || configured.isBlank()) {
            configured = System.getenv(ENV);
        }

        if (configured == null || configured.isBlank()) {
            return DEFAULTS;
        }

        List<String> origins = Arrays.stream(configured.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();

        return origins.isEmpty() ? DEFAULTS : origins;
    }
}