package com.observe.domain.analysis.model.methods;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CompilationKindTest {

    @Test
    void normalizes_surrounding_whitespace_and_case() {
        assertThat(CompilationKind.from(" OSR ")).isEqualTo(CompilationKind.OSR);
        assertThat(CompilationKind.from("\tC2n ")).isEqualTo(CompilationKind.C2N);
        assertThat(CompilationKind.from("  Ap")).isEqualTo(CompilationKind.AOT_PRELOAD);
    }

    @Test
    void returns_null_for_absent_or_blank_values() {
        assertThat(CompilationKind.from(null)).isNull();
        assertThat(CompilationKind.from("")).isNull();
        assertThat(CompilationKind.from("   ")).isNull();
    }

    @Test
    void preserves_unknown_for_unrecognized_values() {
        assertThat(CompilationKind.from("made up")).isEqualTo(CompilationKind.UNKNOWN);
    }
}
