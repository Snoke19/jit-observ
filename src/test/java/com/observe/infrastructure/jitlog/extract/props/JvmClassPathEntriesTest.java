package com.observe.infrastructure.jitlog.extract.props;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JvmClassPathEntriesTest {

    @Test
    void splits_unix_classpath_in_order() {
        assertThat(JvmClassPathEntries.classPathEntries("/app/classes:/app/lib/a.jar:/app/lib/b.jar"))
            .containsExactly("/app/classes", "/app/lib/a.jar", "/app/lib/b.jar");
    }

    @Test
    void splits_windows_classpath_in_order() {
        assertThat(JvmClassPathEntries.classPathEntries("C:\\app\\classes;D:\\app\\lib\\a.jar"))
            .containsExactly("C:\\app\\classes", "D:\\app\\lib\\a.jar");
    }

    @Test
    void does_not_treat_windows_drive_letter_colons_as_separators() {
        assertThat(JvmClassPathEntries.classPathEntries("C:\\app\\classes"))
            .containsExactly("C:\\app\\classes");
        assertThat(JvmClassPathEntries.classPathEntries("C:/app/classes"))
            .containsExactly("C:/app/classes");
        assertThat(JvmClassPathEntries.classPathEntries("/a:C:/b"))
            .containsExactly("/a", "C:/b");
    }

    @Test
    void empty_null_or_blank_classpath_has_no_entries() {
        assertThat(JvmClassPathEntries.classPathEntries(null)).isEmpty();
        assertThat(JvmClassPathEntries.classPathEntries("")).isEmpty();
        assertThat(JvmClassPathEntries.classPathEntries("   ")).isEmpty();
    }

    @Test
    void trims_whitespace_and_skips_blank_entries() {
        assertThat(JvmClassPathEntries.classPathEntries("  /app/classes ;; /app/lib/a.jar  "))
            .containsExactly("/app/classes", "/app/lib/a.jar");
    }

    @Test
    void skips_duplicates_keeping_first_occurrence_and_insertion_order() {
        assertThat(JvmClassPathEntries.classPathEntries("/b:/a:/b:/c:/a"))
            .containsExactly("/b", "/a", "/c");
    }

    @Test
    void entries_are_unmodifiable() {
        Set<String> entries = JvmClassPathEntries.classPathEntries("/a:/b");

        assertThatThrownBy(() -> entries.add("/c"))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}
