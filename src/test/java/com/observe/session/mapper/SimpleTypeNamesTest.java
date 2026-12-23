package com.observe.session.mapper;

import com.observe.domain.compiled_methods.mapper.SimpleTypeNames;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SimpleTypeNames strips package qualifiers, keeps every other separator")
class SimpleTypeNamesTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "java.lang.String, String",
        "int, int",
        "void, void",
        "com.demo.Alpha, Alpha",
        "com.demo.Outer$Inner, Outer$Inner",
        "java.lang.String[], String[]",
        "java.lang.String[][], String[][]",
        "java.util.List<java.lang.String>, List<String>",
        "'java.util.Map<java.lang.String, java.lang.Integer>', 'Map<String, Integer>'",
        "'java.util.Map<java.lang.String, java.util.List<java.lang.Integer>>[]', 'Map<String, List<Integer>>[]'",
        "? extends java.lang.Number, ? extends Number",
        "T, T",
        "'java.util.Map<java.lang.String,java.lang.Integer>', 'Map<String,Integer>'",
        "Alpha, Alpha",
    })
    void simple_strips_only_the_package_qualifier(String typeName, String expected) {
        assertThat(SimpleTypeNames.simple(typeName)).isEqualTo(expected);
    }

    @Test
    void simple_passes_null_through() {
        assertThat(SimpleTypeNames.simple(null)).isNull();
        assertThat(SimpleTypeNames.simple("")).isEmpty();
    }

    @Test
    void simpleAll_maps_every_entry() {
        assertThat(SimpleTypeNames.simpleAll(new String[]{"java.lang.String", "int"}))
            .containsExactly("String", "int");
    }

    @Test
    void simpleAll_passes_null_through() {
        assertThat(SimpleTypeNames.simpleAll(null)).isNull();
        assertThat(SimpleTypeNames.simpleAll(new String[0])).isEmpty();
    }
}
