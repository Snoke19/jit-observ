package com.observe.domain.analysis.model;

import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

@Data
@Builder
@AllArgsConstructor
public final class AnalysisReport implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final ParserInfo parserInfo;
    private CompiledMethodsInfo compiledMethodsInfo;
}
