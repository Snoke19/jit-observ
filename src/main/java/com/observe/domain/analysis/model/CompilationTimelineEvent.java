package com.observe.domain.analysis.model;

import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;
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

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MethodRef {

        private UUID methodId;
        private String name;
    }

    public enum Type {
        QUEUE,
        NMETHOD
    }
}
