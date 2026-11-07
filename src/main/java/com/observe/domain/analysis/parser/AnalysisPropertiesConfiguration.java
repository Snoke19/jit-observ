package com.observe.domain.analysis.parser;

import org.apache.commons.configuration2.PropertiesConfiguration;
import org.apache.commons.configuration2.builder.FileBasedConfigurationBuilder;
import org.apache.commons.configuration2.builder.fluent.Parameters;

import java.net.URL;
import java.util.List;

public final class AnalysisPropertiesConfiguration {

    private final PropertiesConfiguration configuration;

    private AnalysisPropertiesConfiguration(PropertiesConfiguration configuration) {
        this.configuration = configuration;
    }

    public static AnalysisPropertiesConfiguration of(List<String> classLocations,
                                                     List<String> sourceLocations,
                                                     String projectDirectory,
                                                     String artifactsDirectory,
                                                     boolean includeJdkSources,
                                                     String jdkHome) {
        PropertiesConfiguration configuration = new PropertiesConfiguration();

        configuration.setProperty("classLocations", classLocations);
        configuration.setProperty("sourceLocations", sourceLocations);
        configuration.setProperty("projectDirectory", projectDirectory);
        configuration.setProperty("artifactsDirectory", artifactsDirectory);
        configuration.setProperty("includeJdkSources", includeJdkSources);
        configuration.setProperty("jdkHome", jdkHome);

        return new AnalysisPropertiesConfiguration(configuration);
    }

    public static AnalysisPropertiesConfiguration empty() {
        return new AnalysisPropertiesConfiguration(new PropertiesConfiguration());
    }

    public static AnalysisPropertiesConfiguration loadDefaults() throws Exception {
        URL resource = AnalysisPropertiesConfiguration.class.getClassLoader()
            .getResource("application.properties");

        if (resource == null) {
            throw new IllegalStateException("Configuration file not found: application.properties");
        }

        Parameters parameters = new Parameters();

        FileBasedConfigurationBuilder<PropertiesConfiguration> builder =
            new FileBasedConfigurationBuilder<>(PropertiesConfiguration.class)
                .configure(parameters.properties().setURL(resource));

        return new AnalysisPropertiesConfiguration(builder.getConfiguration());
    }

    public List<String> getClassLocations() {
        return configuration.getList(String.class, "classLocations", List.of());
    }

    public List<String> getSourceLocations() {
        return configuration.getList(String.class, "sourceLocations", List.of());
    }

    public String getProjectDirectory() {
        return configuration.getString("projectDirectory");
    }

    public String getArtifactsDirectory() {
        return configuration.getString("artifactsDirectory");
    }

    public boolean isIncludeJdkSources() {
        return configuration.getBoolean("includeJdkSources", false);
    }

    public String getJdkHome() {
        return configuration.getString("jdkHome");
    }
}