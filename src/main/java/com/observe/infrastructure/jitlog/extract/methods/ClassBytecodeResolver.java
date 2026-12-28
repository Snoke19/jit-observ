package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.loader.BytecodeLoader;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.bytecode.ClassBC;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchProcessLock;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public final class ClassBytecodeResolver {

    private final List<String> classLocations;
    private final ClassLocationIndex classLocationIndex;
    private String currentClass;
    private ClassBC currentBytecode;

    public ClassBytecodeResolver(List<String> classLocations) {
        this.classLocations = classLocations == null ? List.of() : List.copyOf(classLocations);
        this.classLocationIndex = new ClassLocationIndex(this.classLocations);
    }

    /**
     * Warnings collected while inspecting class locations, e.g. unreadable archives.
     */
    public List<String> warnings() {
        return classLocationIndex.warnings();
    }

    public MemberBytecode resolve(IMetaMember member, String classSignature) {
        if (member == null || !classLocationIndex.contains(classSignature)) return null;

        if (!classSignature.equals(currentClass)) {
            currentClass = classSignature;
            currentBytecode = null;
            try {
                currentBytecode = JitWatchProcessLock.call(
                    () -> BytecodeLoader.fetchBytecodeForClass(classLocations, classSignature, true));
            } catch (RuntimeException e) {
                log.error("Could not read bytecode for {}", classSignature, e);
            }
        }
        ClassBC classBytecode = currentBytecode;

        if (classBytecode == null) return null;

        MemberBytecode bytecode;
        try {
            bytecode = classBytecode.getMemberBytecode(member);
        } catch (RuntimeException e) {
            log.error("Could not resolve bytecode for {}", classSignature, e);
            return null;
        }

        return bytecode;
    }
}
