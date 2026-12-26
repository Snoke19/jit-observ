package com.observe.domain.analysis.model.methods;

import com.observe.domain.compiled_methods.model.Level;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class LevelTest {

    @Test
    void missing_level_is_empty() {
        assertThat(Level.fromValue(null)).isEmpty();
    }

    @Nested
    @DisplayName("getValue")
    class GetValue {

        @Test
        void each_constant_exposes_its_declared_value() {
            assertThat(Level.LEVEL_0.getValue()).isEqualTo(0);
            assertThat(Level.LEVEL_1.getValue()).isEqualTo(1);
            assertThat(Level.LEVEL_2.getValue()).isEqualTo(2);
            assertThat(Level.LEVEL_3.getValue()).isEqualTo(3);
            assertThat(Level.LEVEL_4.getValue()).isEqualTo(4);
        }
    }

    @Nested
    @DisplayName("fromValue")
    class FromValue {

        @ParameterizedTest
        @EnumSource(Level.class)
        void resolves_every_constant_by_its_own_value(Level level) {
            assertThat(Level.fromValue(level.getValue())).contains(level);
        }

        @Test
        void empty_for_a_value_with_no_matching_constant() {
            assertThat(Level.fromValue(99)).isEmpty();
        }

        @Test
        void empty_for_a_negative_value() {
            assertThat(Level.fromValue(-1)).isEmpty();
        }

        @Test
        void never_returns_null_itself() {
            Optional<Level> result = Level.fromValue(0);

            assertThat(result).isNotNull();
        }
    }
}
