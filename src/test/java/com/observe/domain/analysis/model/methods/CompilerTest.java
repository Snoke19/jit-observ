package com.observe.domain.analysis.model.methods;

import com.observe.domain.compiled_methods.model.Compiler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class CompilerTest {

    @Nested
    @DisplayName("classify")
    class Classify {

        @ParameterizedTest(name = "classify(\"{0}\") = {1}")
        @CsvSource({
            "c1, C1",
            "C1, C1",
            "c2, C2",
            "C2, C2",
            "' c1 ', C1",
            "'  C2', C2"
        })
        void maps_recognized_codes_case_insensitively_and_trims(String name, com.observe.domain.compiled_methods.model.Compiler expected) {
            assertThat(com.observe.domain.compiled_methods.model.Compiler.classify(name)).isEqualTo(expected);
        }

        @Test
        void trims_tabs_as_well_as_spaces() {
            assertThat(com.observe.domain.compiled_methods.model.Compiler.classify("\tc1 ")).isEqualTo(com.observe.domain.compiled_methods.model.Compiler.C1);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t", "c3", "c1x", "xc1", "1", "jvmci", "graal", "JVMCI"})
        void returns_null_for_unknown_or_absent_names(String name) {
            assertThat(com.observe.domain.compiled_methods.model.Compiler.classify(name)).isNull();
        }

        @ParameterizedTest
        @EnumSource(com.observe.domain.compiled_methods.model.Compiler.class)
        void round_trips_every_constant_via_its_lowercase_name(com.observe.domain.compiled_methods.model.Compiler compiler) {
            assertThat(Compiler.classify(compiler.name().toLowerCase(Locale.ROOT))).isEqualTo(compiler);
        }
    }
}