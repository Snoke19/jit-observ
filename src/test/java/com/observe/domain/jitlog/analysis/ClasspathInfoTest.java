package com.observe.domain.jitlog.analysis;

import com.observe.infrastructure.jitlog.extract.info.records.ClasspathInfo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ClasspathInfoTest {

    @Test
    void test_class_path() {
        Set<String> locations = new LinkedHashSet<>(List.of("/classes"));
        List<String> warnings = new ArrayList<>(List.of("config warning"));
        ClasspathInfo classpath = new ClasspathInfo(locations, warnings);
        locations.add("/later");
        warnings.add("later warning");

        assertThat(classpath.classLocations()).containsExactly("/classes");
        assertThat(classpath.warnings()).containsExactly("config warning");
        assertThatThrownBy(() -> classpath.classLocations().add("/other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> classpath.warnings().add("other")).isInstanceOf(UnsupportedOperationException.class);
    }
}
