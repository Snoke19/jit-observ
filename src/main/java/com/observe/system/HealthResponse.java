package com.observe.system;

/**
 * Health/readiness body served by {@code GET /api/health}.
 *
 * <p>Values are the frozen literals {@code UP} and {@code DOWN}. The server
 * only starts listening after migrations and startup reconciliation, so
 * {@code UP} also means ready to serve traffic.
 */
public record HealthResponse(String status, String database, String storage) {
}
