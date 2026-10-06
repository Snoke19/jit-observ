package com.observe.system;

import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;

import java.util.Objects;

public final class HealthController {

    private final HealthService health;

    public HealthController(HealthService health) {
        this.health = Objects.requireNonNull(health, "health");
    }

    public void register(RoutesConfig routes) {
        routes.get("/api/health", this::check);
    }

    private void check(Context ctx) {
        HealthResponse response = health.check();
        if ("UP".equals(response.status())) {
            ctx.status(200).json(response);
        } else {
            ctx.status(503).json(response);
        }
    }
}
