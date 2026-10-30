package com.observe.session;

import org.apache.commons.configuration2.PropertiesConfiguration;
import org.apache.commons.configuration2.builder.FileBasedConfigurationBuilder;
import org.apache.commons.configuration2.builder.fluent.Parameters;

import java.net.URL;
import java.util.List;

public final class SessionAnalysisConfiguration {

    private final PropertiesConfiguration configuration;

    private SessionAnalysisConfiguration(PropertiesConfiguration configuration) {
        this.configuration = configuration;
    }

    public static SessionAnalysisConfiguration of(List<String> classLocations,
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

        return new SessionAnalysisConfiguration(configuration);
    }

    public static SessionAnalysisConfiguration empty() {
        return new SessionAnalysisConfiguration(new PropertiesConfiguration());
    }

    public static SessionAnalysisConfiguration loadDefaults() throws Exception {
        URL resource = SessionAnalysisConfiguration.class
            .getClassLoader()
            .getResource("application.properties");

        if (resource == null) {
            throw new IllegalStateException(
                "Configuration file not found: application.properties"
            );
        }

        Parameters parameters = new Parameters();

        FileBasedConfigurationBuilder<PropertiesConfiguration> builder =
            new FileBasedConfigurationBuilder<>(PropertiesConfiguration.class)
                .configure(parameters.properties().setURL(resource));

        return new SessionAnalysisConfiguration(builder.getConfiguration());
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