package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.IMetaMember;
import com.observe.domain.session.dto.CompilationKind;
import com.observe.domain.session.dto.CompilationStatus;
import com.observe.domain.session.dto.Compiler;
import com.observe.domain.session.dto.Level;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompiledMethodInfo {

    private final List<CompilationEntry> compilations = new ArrayList<>();
    private String memberSignature;
    private String classSignature;
    private String memberName;
    private String returnTypeName;
    private String[] paramTypeNames;
    private boolean constructor;
    private boolean compiled;
    private boolean hasClassBytecode;
    private int emittedCount;
    private boolean missingClassDefinition;

    public CompiledMethodInfo(IMetaMember member) {
        this.memberSignature = member.getFullyQualifiedMemberName();
        this.memberName = member.getMemberName();
        this.returnTypeName = member.getReturnTypeName();
        this.paramTypeNames = member.getParamTypeNames();
        this.constructor = member.isConstructor();
        this.compiled = member.isCompiled();

        String className = null;
        boolean hasBytecode = false;
        boolean missingDef = false;

        try {
            if (member.getMetaClass() != null) {
                className = member.getMetaClass().getFullyQualifiedName();
                hasBytecode = member.getMetaClass().hasClassBytecode();
                missingDef = member.getMetaClass().isMissingDef();
            }
        } catch (RuntimeException ignored) {
            // Metadata-only member (hidden class, generated lambda).
        }

        this.classSignature = className;
        this.hasClassBytecode = hasBytecode;
        this.missingClassDefinition = missingDef;
    }

    private static Compiler toCompiler(String value) {
        if (value == null) {
            return Compiler.UNKNOWN;
        }

        try {
            return Compiler.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Compiler.UNKNOWN;
        }
    }

    public void addCompilation(CompilationEntry entry) {
        compilations.add(Objects.requireNonNull(entry));

        if (entry.isEmitted()) {
            emittedCount++;
        }
    }

    public boolean isEmitted() {
        return emittedCount > 0;
    }

    public CompilationEntry lastCompilation() {
        return compilations.isEmpty()
            ? null
            : compilations.get(compilations.size() - 1);
    }

    public Compiler getLastCompiler() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : toCompiler(last.getCompiler());
    }

    public CompilationKind getLastCompilationKind() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getCompilationKind() : null;
    }

    public CompilationStatus getLastCompilationStatus() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getStatus() : null;
    }

    public String getLastCompileId() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getCompileId() : null;
    }

    public String getLastFailureReason() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getFailureReason() : null;
    }

    public Level getLastLevel() {
        CompilationEntry last = lastCompilation();

        if (last == null || last.getLevel() == null) {
            return null;
        }

        return Arrays.stream(Level.values())
            .filter(level -> level.ordinal() == last.getLevel())
            .findFirst()
            .orElse(null);
    }

    public Long getLastiicount() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getIicount();
    }

    public Integer getLastNativeSize() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getNativeSize();
    }

    public Map<Compiler, Integer> getCompilerCounts() {
        Map<Compiler, Integer> counts = new EnumMap<>(Compiler.class);

        for (CompilationEntry entry : compilations) {
            counts.merge(toCompiler(entry.getCompiler()), 1, Integer::sum);
        }

        return counts;
    }

    public int getCompilerCountsSum() {
        return compilations.size();
    }

    public Double getLastQueuedSeconds() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getQueuedSeconds();
    }

    public Double getLastCompileStartSeconds() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getStartSeconds();
    }

    public Double getLastCompileEmitSeconds() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getEmitSeconds();
    }
}
