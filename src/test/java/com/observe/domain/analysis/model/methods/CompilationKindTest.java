package com.observe.domain.analysis.model.methods;

import com.observe.domain.compiled_methods.model.CompilationKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class CompilationKindTest {

    @Nested
    @DisplayName("from")
    class From {

        @ParameterizedTest(name = "from(\"{0}\") = {1}")
        @CsvSource({
            "unloaded, UNLOADED",
            "osr, OSR",
            "c2n, C2N",
            "c2i, C2I",
            "a, AOT",
            "ap, AOT_PRELOAD",
            "cnt, CONTINUATION_NATIVE"
        })
        void maps_every_recognized_code(String code, CompilationKind expected) {
            assertThat(CompilationKind.from(code)).isEqualTo(expected);
        }

        @ParameterizedTest(name = "from(\"{0}\") = {1}")
        @CsvSource({
            "' OSR ', OSR",
            "'  Ap', AOT_PRELOAD",
            "' a ', AOT",
            "c2I, C2I",
            "UNLOADED, UNLOADED",
            "CNT, CONTINUATION_NATIVE"
        })
        void normalizes_surrounding_whitespace_and_case(String input, CompilationKind expected) {
            assertThat(CompilationKind.from(input)).isEqualTo(expected);
        }

        @Test
        void trims_tabs_as_well_as_spaces() {
            assertThat(CompilationKind.from("\tC2n ")).isEqualTo(CompilationKind.C2N);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t", "   "})
        void returns_null_for_absent_or_blank_values(String input) {
            assertThat(CompilationKind.from(input)).isNull();
        }

        @ParameterizedTest(name = "from(\"{0}\") = UNKNOWN")
        @ValueSource(strings = {"made up", "aot", "c2", "1", "OSRX"})
        void unrecognized_values_map_to_unknown(String input) {
            assertThat(CompilationKind.from(input)).isEqualTo(CompilationKind.UNKNOWN);
        }
    }

    @Nested
    @DisplayName("label")
    class Label {

        @ParameterizedTest
        @EnumSource(CompilationKind.class)
        void every_label_is_present(CompilationKind kind) {
            assertThat(kind.getLabel()).isNotBlank();
        }

        @Test
        void labels_are_unique() {
            Set<String> labels = Arrays.stream(CompilationKind.values())
                .map(CompilationKind::getLabel)
                .collect(Collectors.toSet());

            assertThat(labels).hasSize(CompilationKind.values().length);
        }
    }
}