package com.observe.infrastructure.jitlog.parser;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnalysisReportAssemblerTest {

    @Test
    void rejects_null_session() {
        assertThatThrownBy(() -> AnalysisReportAssembler.assemble(null))
            .isInstanceOf(NullPointerException.class);
    }
}
