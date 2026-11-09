package com.observe.domain.analysis.parser;

import java.util.ArrayList;
import java.util.List;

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

    public boolean includeJdkSourcesOrDefault() {
        return includeJdkSources == null || includeJdkSources;
    }

    public LogFormat logFormatOrDefault() {
        return logFormat == null ? LogFormat.HOTSPOT : logFormat;
    }

    public static List<String> parseLocationList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }

        List<String> locations = new ArrayList<>();
        for (String value : values) {
            if (value == null) continue;
            for (String part : value.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    locations.add(trimmed);
                }
            }
        }
        return locations.isEmpty() ? null : locations;
    }

    public static Boolean parseIncludeJdkSources(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.equalsIgnoreCase("true")) {
            return true;
        }
        if (value.equalsIgnoreCase("false")) {
            return false;
        }
        throw new IllegalArgumentException("Invalid 'includeJdkSources' value: '" + value + "'. Expected 'true' or 'false'");
    }
}
