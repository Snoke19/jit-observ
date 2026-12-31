package com.observe.domain.jitlog;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ParserInfoTest {

    @Test
    void builderShouldDefaultListFieldsToEmptyLists() {
        ParserInfo info = ParserInfo.builder().build();

        assertThat(info.getWarnings()).isNotNull().isEmpty();
        assertThat(info.getParserMessages()).isNotNull().isEmpty();
        assertThat(info.getParseErrors()).isNotNull().isEmpty();
    }
}
