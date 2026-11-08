package com.observe.domain.analysis.parser;

import java.util.List;

/**
 * Per-request parsing configuration, supplied explicitly with every upload
 * instead of being read from a global properties file. Each parsing operation
 * receives its own instance, so concurrent requests with different
 * configurations cannot interfere with one another.
 *
 * <p>All fields are request-shaped and may be null, meaning "use the existing
 * default / fallback behavior":</p>
 * <ul>
 *   <li>{@code logFormat} null: HotSpot LogCompilation — JITWatch 1.7.0
 *       exposes no automatic log-format detection, so the format is chosen per
 *       request and the default is explicit, documented in the API contract;</li>
 *   <li>{@code projectDirectory} null/blank: resolved locations fall back to
 *       the staged log's directory;</li>
 *   <li>{@code classLocations}/{@code sourceLocations} null: no locations;</li>
 *   <li>{@code artifactsDirectory} null/blank: the staged log's directory is
 *       searched for the JITWatch dump directories;</li>
 *   <li>{@code includeJdkSources} null: {@code true} — use
 *       {@link #includeJdkSourcesOrDefault()};</li>
 *   <li>{@code jdkHome} null/blank: the running JVM's {@code java.home}; an
 *       unusable value only produces a warning, never a failure.</li>
 * </ul>
 *
 * <p>Built by the upload controller from the multipart request body fields
 * ({@code logFormat}, {@code projectDirectory}, {@code classLocations},
 * {@code sourceLocations}, {@code artifactsDirectory}, {@code includeJdkSources},
 * {@code jdkHome}); every request carries its own instance.</p>
 */
public record ParseConfiguration(
    LogFormat logFormat,
    String projectDirectory,
    List<String> classLocations,
    List<String> sourceLocations,
    String artifactsDirectory,
    Boolean includeJdkSources,
    String jdkHome) {

    public ParseConfiguration {
        classLocations = classLocations == null ? List.of() : List.copyOf(classLocations);
        sourceLocations = sourceLocations == null ? List.of() : List.copyOf(sourceLocations);
    }

    /**
     * @return the configured value, or {@code true} when the request omitted
     * the field — omission must stay distinguishable from an explicit
     * {@code false}, which disables JDK source resolution entirely
     */
    public boolean includeJdkSourcesOrDefault() {
        return includeJdkSources == null || includeJdkSources;
    }

    /**
     * @return the configured format, or HotSpot LogCompilation when the
     * request omitted the field
     */
    public LogFormat logFormatOrDefault() {
        return logFormat == null ? LogFormat.HOTSPOT : logFormat;
    }
}
