package com.observe.domain.analysis.report.timeline;

import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationTimelineEvent {

    private Type type;
    private Double timestampSeconds;
    private String compileId;
    private MethodRef method;
    private Compiler compiler;
    private CompilationKind compilationKind;
    private Level level;

    public enum Type {
        QUEUE,
        NMETHOD
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MethodRef {

        private UUID methodId;
        private String methodName;
        private String signature;
        private String returnTypeName;
        private String[] paramTypeNames;
    }
}
