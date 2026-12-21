package com.observe.domain.histogram;

import io.javalin.http.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
    void delegates_all_histogram_endpoints_without_bin_count() {
        when(ctx.pathParam("workspaceId")).thenReturn(WORKSPACE_ID);
        when(ctx.pathParam("sessionId")).thenReturn(SESSION_ID);

        controller.getCompilationTimeHistogramPoint(ctx);
        controller.getBytecodeSizeHistogramPoint(ctx);
        controller.getNativeSizeHistogramPoint(ctx);

        verify(service).findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID);
        verify(service).findBytecodeSizesHistogram(WORKSPACE_ID, SESSION_ID);
        verify(service).findNativeSizesHistogram(WORKSPACE_ID, SESSION_ID);
    }
}
