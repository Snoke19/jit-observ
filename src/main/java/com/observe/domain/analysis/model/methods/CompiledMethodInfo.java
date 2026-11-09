package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.IMetaMember;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class CompiledMethodInfo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String memberSignature;
    private final String classSignature;
    private final String memberName;
    private final String returnTypeName;
    private final String[] paramTypeNames;
    private final boolean constructor;
    private final boolean compiled;
    private final boolean hasClassBytecode;
    private final boolean missingClassDefinition;

    private final List<CompilationEntry> compilations = new ArrayList<>();

    private int compilationCount;
    private int emittedCount;
    private int unknownNativeSizeCount;
    private int nativeBytesKnown;

    private Double firstEmitSeconds;
    private Double lastEmitSeconds;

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
            // Metadata-only member (hidden class, generated lambda): identity stays as logged.
        }
        this.classSignature = className;
        this.hasClassBytecode = hasBytecode;
        this.missingClassDefinition = missingDef;
    }

    public void addCompilation(CompilationEntry entry) {
        compilations.add(entry);
        compilationCount = compilations.size();

        if (entry.isEmitted()) {
            emittedCount++;
        }

        if (entry.getNativeSize() == null) {
            unknownNativeSizeCount++;
        } else {
            nativeBytesKnown += entry.getNativeSize();
        }

        Double emit = entry.getEmitSeconds();
        if (emit != null) {
            if (firstEmitSeconds == null || emit < firstEmitSeconds) {
                firstEmitSeconds = emit;
            }
            if (lastEmitSeconds == null || emit > lastEmitSeconds) {
                lastEmitSeconds = emit;
            }
        }
    }

    public boolean isEmitted() {
        return emittedCount > 0;
    }
}
