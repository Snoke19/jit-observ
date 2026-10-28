package com.observe.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("log header classpath")
class SessionFactoryClasspathTest {

    @Test
    void splitsWindowsEntriesOnSemicolon() {
        assertThat(SessionFactory.classLocations("java.class.path=C:\\app\\classes;C:\\app\\lib\\dep.jar"))
            .containsExactly("C:\\app\\classes", "C:\\app\\lib\\dep.jar");
    }

    @Test
    void doesNotSplitSingleWindowsPathAtDriveColon() {
        assertThat(SessionFactory.classLocations("java.class.path=C:\\app\\classes"))
            .containsExactly("C:\\app\\classes");
    }

    @Test
    void splitsUnixEntriesOnColon() {
        assertThat(SessionFactory.classLocations("java.class.path=/app/classes:/app/lib/dep.jar"))
            .containsExactly("/app/classes", "/app/lib/dep.jar");
    }

    @Test
    void dropsPrefixAndBlankEntries() {
        assertThat(SessionFactory.classLocations("java.class.path= ; C:\\app\\classes ; "))
            .containsExactly("C:\\app\\classes");
    }

    @Test
    void returnsEmptyListForBlankClasspath() {
        assertThat(SessionFactory.classLocations("java.class.path=")).isEmpty();
    }
}