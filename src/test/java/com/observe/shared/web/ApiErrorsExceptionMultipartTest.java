package com.observe.shared.web;

import io.javalin.http.Context;
import jakarta.servlet.ServletException;
import org.eclipse.jetty.http.HttpException;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletionException;

import static org.mockito.Mockito.*;

class ApiErrorsExceptionMultipartTest {

    private static ServletException multipartFailure(Throwable cause) {
        return new ServletException(new HttpException.RuntimeException(400, "bad multipart", new CompletionException(cause)));
    }

    @Test
    void multipartSizeFailuresReturn413() {
        for (String message : new String[]{
            "max length exceeded: 104857600",
            "max file size exceeded: 104857600",
            "max memory file size exceeded: 10485760",
            "headers max length exceeded: 8192",
            "Form is larger than max length 200000"
        }) {
            Context ctx = mock(Context.class);
            when(ctx.status(413)).thenReturn(ctx);
            ApiErrors.handleServletException(multipartFailure(new IllegalStateException(message)), ctx);
            verify(ctx).json(ApiError.of(ApiErrorCode.PAYLOAD_TOO_LARGE, "Uploaded file exceeds the allowed size"));
        }
    }

    @Test
    void malformedMultipartRequestsReturn400() {
        for (Throwable cause : new Throwable[]{
            new IllegalStateException("No multipart boundary parameter in Content-Type"),
            new IllegalArgumentException("Invalid boundary: must consists of 1 to 70 characters"),
            new IllegalStateException("Unexpected end of multipart"),
            new IllegalStateException("max length exceeded: not-a-number")
        }) {
            Context ctx = mock(Context.class);
            when(ctx.status(400)).thenReturn(ctx);
            ApiErrors.handleServletException(multipartFailure(cause), ctx);
            verify(ctx).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, "Malformed multipart request"));
        }
    }

    @Test
    void unrelatedServletFailuresRemainInternalErrors() {
        for (ServletException failure : new ServletException[]{
            new ServletException(new IllegalStateException("max length exceeded: 104857600")),
            new ServletException(new HttpException.RuntimeException(400, "other error", new IllegalStateException("max length exceeded: 104857600"))),
            new ServletException(new HttpException.RuntimeException(500, "bad multipart", new IllegalStateException("max length exceeded: 104857600"))),
            new ServletException("unrelated failure")
        }) {
            Context ctx = mock(Context.class);
            when(ctx.status(500)).thenReturn(ctx);
            ApiErrors.handleServletException(failure, ctx);
            verify(ctx).json(ApiError.of(ApiErrorCode.INTERNAL_ERROR, "Internal server error"));
        }
    }
}
