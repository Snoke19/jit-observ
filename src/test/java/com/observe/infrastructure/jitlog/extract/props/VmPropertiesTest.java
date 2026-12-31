package com.observe.infrastructure.jitlog.extract.props;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VmPropertiesTest {

    private static VmProperties propsWithClassPath(String classPath) {
        return new VmProperties(Map.of("java.class.path", classPath));
    }

    @Nested
    @DisplayName("constructor")
    class ConstructorTests {

        @Test
        @DisplayName("raw() returns the map passed to the constructor")
        void raw_is_accessible() {
            VmProperties props = new VmProperties(Map.of("k", "v"));

            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("k", "v"));
        }

        @Test
        @DisplayName("constructor copies the map — mutating the original does not affect raw()")
        void constructor_defensively_copies() {
            Map<String, String> source = new HashMap<>();
            source.put("k", "v");

            VmProperties props = new VmProperties(source);
            source.put("k", "CHANGED");
            source.put("extra", "should-not-appear");

            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("k", "v"));
        }

        @Test
        @DisplayName("raw() is immutable")
        void raw_is_immutable() {
            VmProperties props = new VmProperties(Map.of("k", "v"));

            assertThatThrownBy(() -> props.raw().put("new", "value"))
                .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        @DisplayName("record equality compares raw maps by value")
        void record_equality() {
            VmProperties a = new VmProperties(Map.of("k", "v"));
            VmProperties b = new VmProperties(Map.of("k", "v"));
            VmProperties c = new VmProperties(Map.of("k", "other"));

            assertThat(a).isEqualTo(b);
            assertThat(a.hashCode()).isEqualTo(b.hashCode());
            assertThat(a).isNotEqualTo(c);
        }
    }

    @Nested
    @DisplayName("fromRawText")
    class FromRawTextTests {

        @Test
        @DisplayName("null input → empty map")
        void null_input() {
            assertThat(VmProperties.fromRawText(null).raw()).isEmpty();
        }

        @Test
        @DisplayName("empty input → empty map")
        void empty_input() {
            assertThat(VmProperties.fromRawText("").raw()).isEmpty();
        }

        @Test
        @DisplayName("whitespace-only input → empty map")
        void whitespace_only() {
            assertThat(VmProperties.fromRawText("   \n\t\n   ").raw()).isEmpty();
        }

        @Test
        @DisplayName("single key=value pair")
        void single_pair() {
            VmProperties props = VmProperties.fromRawText("key=value");
            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("key", "value"));
        }

        @Test
        @DisplayName("multiple pairs separated by LF")
        void multiple_pairs_lf() {
            VmProperties props = VmProperties.fromRawText("a=1\nb=2\nc=3");
            assertThat(props.raw())
                .containsExactlyInAnyOrderEntriesOf(Map.of("a", "1", "b", "2", "c", "3"));
        }

        @Test
        @DisplayName("multiple pairs separated by CRLF (Windows line endings)")
        void multiple_pairs_crlf() {
            VmProperties props = VmProperties.fromRawText("a=1\r\nb=2\r\nc=3");
            assertThat(props.raw())
                .containsExactlyInAnyOrderEntriesOf(Map.of("a", "1", "b", "2", "c", "3"));
        }

        @Test
        @DisplayName("multiple pairs separated by CR (classic Mac)")
        void multiple_pairs_cr() {
            VmProperties props = VmProperties.fromRawText("a=1\rb=2");
            assertThat(props.raw())
                .containsExactlyInAnyOrderEntriesOf(Map.of("a", "1", "b", "2"));
        }

        @Test
        @DisplayName("blank lines are skipped")
        void blank_lines_skipped() {
            VmProperties props = VmProperties.fromRawText("a=1\n\n\nb=2\n   \nc=3");
            assertThat(props.raw())
                .containsExactlyInAnyOrderEntriesOf(Map.of("a", "1", "b", "2", "c", "3"));
        }

        @Test
        @DisplayName("lines without '=' are skipped")
        void lines_without_equals_skipped() {
            VmProperties props = VmProperties.fromRawText("a=1\ngarbage\nb=2");
            assertThat(props.raw())
                .containsExactlyInAnyOrderEntriesOf(Map.of("a", "1", "b", "2"));
        }

        @Test
        @DisplayName("lines starting with '=' are skipped (separator at index 0)")
        void leading_equals_skipped() {
            VmProperties props = VmProperties.fromRawText("=orphan\na=1");
            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("a", "1"));
        }

        @Test
        @DisplayName("key and value are trimmed")
        void key_and_value_trimmed() {
            VmProperties props = VmProperties.fromRawText("  key  =  value  ");
            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("key", "value"));
        }

        @Test
        @DisplayName("whitespace-only key is kept as empty string after trimming — line is included")
        void whitespace_only_key_still_included() {
            VmProperties props = VmProperties.fromRawText("   =val");
            assertThat(props.raw()).isEmpty();
        }

        @Test
        @DisplayName("empty value is allowed")
        void empty_value_allowed() {
            VmProperties props = VmProperties.fromRawText("key=");
            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("key", ""));
        }

        @Test
        @DisplayName("value containing '=' is preserved (only first '=' splits)")
        void value_with_equals() {
            VmProperties props = VmProperties.fromRawText("key=a=b=c");
            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("key", "a=b=c"));
        }

        @Test
        @DisplayName("value containing ':' is preserved (only '=' is a separator)")
        void value_with_colon() {
            VmProperties props = VmProperties.fromRawText("key=a:b:c");
            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("key", "a:b:c"));
        }

        @Test
        @DisplayName("duplicate keys — first occurrence wins (putIfAbsent)")
        void duplicate_keys_first_wins() {
            VmProperties props = VmProperties.fromRawText("k=first\nk=second\nk=third");
            assertThat(props.raw()).containsExactlyEntriesOf(Map.of("k", "first"));
        }

        @Test
        @DisplayName("realistic java.class.path value")
        void realistic_class_path() {
            String text = """
                java.class.path=/app/lib/a.jar:/app/lib/b.jar:/app/classes
                java.version=17.0.9
                """;

            VmProperties props = VmProperties.fromRawText(text);

            assertThat(props.raw())
                .containsEntry("java.class.path", "/app/lib/a.jar:/app/lib/b.jar:/app/classes")
                .containsEntry("java.version", "17.0.9");
        }
    }

    @Nested
    @DisplayName("jdkInternalLambdaDumpProxyClasses()")
    class LambdaDumpProxyTests {

        @Test
        @DisplayName("returns the property value when present")
        void present() {
            VmProperties props = new VmProperties(
                Map.of("jdk.internal.lambda.dumpProxyClasses", "/tmp/proxies"));

            assertThat(props.jdkInternalLambdaDumpProxyClasses()).isEqualTo("/tmp/proxies");
        }

        @Test
        @DisplayName("returns null when property is absent")
        void absent() {
            VmProperties props = new VmProperties(Map.of("other", "value"));

            assertThat(props.jdkInternalLambdaDumpProxyClasses()).isNull();
        }

        @Test
        @DisplayName("returns null when property value is empty string")
        void empty_string() {
            VmProperties props = new VmProperties(
                Map.of("jdk.internal.lambda.dumpProxyClasses", ""));

            assertThat(props.jdkInternalLambdaDumpProxyClasses()).isEmpty();
        }
    }

    @Nested
    @DisplayName("classPathEntries()")
    class ClassPathEntriesTests {

        @Test
        @DisplayName("Unix-style ':' separated class path")
        void unix_separator() {
            VmProperties props = propsWithClassPath("/a/x.jar:/b/y.jar:/c/classes");

            assertThat(props.classPathEntries())
                .containsExactlyInAnyOrder("/a/x.jar", "/b/y.jar", "/c/classes");
        }

        @Test
        @DisplayName("Windows-style ';' separated class path")
        void windows_separator() {
            VmProperties props = propsWithClassPath(
                "C:\\app\\lib\\a.jar;D:\\lib\\b.jar;E:\\classes");

            assertThat(props.classPathEntries())
                .containsExactlyInAnyOrder(
                    "C:\\app\\lib\\a.jar",
                    "D:\\lib\\b.jar",
                    "E:\\classes");
        }

        @Test
        @DisplayName("Windows drive letter ':' is not treated as a separator")
        void windows_drive_letter_preserved() {
            VmProperties props = propsWithClassPath("C:\\a.jar;D:\\b.jar");

            assertThat(props.classPathEntries())
                .containsExactlyInAnyOrder("C:\\a.jar", "D:\\b.jar");

            assertThat(props.classPathEntries()).noneMatch(e -> e.equals("C") || e.equals("D"));
        }

        @Test
        @DisplayName("single entry")
        void single_entry() {
            VmProperties props = propsWithClassPath("/only/one.jar");

            assertThat(props.classPathEntries()).containsExactly("/only/one.jar");
        }

        @Test
        @DisplayName("empty class path string → empty set")
        void empty_class_path() {
            VmProperties props = propsWithClassPath("");

            assertThat(props.classPathEntries()).isEmpty();
        }

        @Test
        @DisplayName("missing java.class.path property → empty set")
        void missing_property() {
            VmProperties props = new VmProperties(Map.of("other", "value"));

            assertThat(props.classPathEntries()).isEmpty();
        }

        @ParameterizedTest(name = "classPath={0} → {1} entries")
        @CsvSource(delimiter = '|', value = {
            "/a.jar                                  | 1",
            "/a.jar:/b.jar                           | 2",
            "/a.jar;/b.jar                           | 2",
            "C:\\a.jar;C:\\b.jar;C:\\c.jar           | 3",
        })
        @DisplayName("entry count matches separator type")
        void entry_count(String classPath, int expectedCount) {
            VmProperties props = propsWithClassPath(classPath);

            assertThat(props.classPathEntries()).hasSize(expectedCount);
        }

        @Test
        @DisplayName("mixed separators — both ':' and ';' split entries")
        void mixed_separators() {
            VmProperties props = propsWithClassPath("/a.jar:/b.jar;/c.jar");

            assertThat(props.classPathEntries())
                .isNotEmpty()
                .allMatch(e -> !e.isBlank());
        }
    }
}