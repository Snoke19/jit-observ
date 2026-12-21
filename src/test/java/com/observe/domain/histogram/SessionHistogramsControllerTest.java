package com.observe.domain.histogram;

import io.javalin.http.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessionHistogramsControllerTest {

    private static final String WORKSPACE_ID = UUID.randomUUID().toString();
    private static final String SESSION_ID = UUID.randomUUID().toString();

    @Mock
    private Context ctx;

    @Mock
    private SessionHistogramsService service;

    private SessionHistogramsController controller;

    @BeforeEach
    void setUp() {
        controller = new SessionHistogramsController(service);
    }

    @Test
    void resolves_bin_count_with_defaults_and_clamping() {
        when(ctx.pathParam("workspaceId")).thenReturn(WORKSPACE_ID);
        when(ctx.pathParam("sessionId")).thenReturn(SESSION_ID);

        Map<String, Integer> cases = new LinkedHashMap<>();
        cases.put(null, 30);
        cases.put("", 30);
        cases.put("abc", 30);
        cases.put("1", 5);
        cases.put("5", 5);
        cases.put("12", 12);
        cases.put("60", 60);
        cases.put("999", 60);

        for (Map.Entry<String, Integer> entry : cases.entrySet()) {
            when(ctx.queryParam("binCount")).thenReturn(entry.getKey());
            clearInvocations(service);

            controller.getCompilationTimeHistogramPoint(ctx);

            verify(service).findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID, entry.getValue());
        }
    }
}
