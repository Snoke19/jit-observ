package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.MetaClass;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;

import java.util.*;

final class MethodReferenceResolver {

    private final Map<MethodKey, CompilationTimelineEvent.MethodRef> refsBySignature;
    private final Map<IMetaMember, Optional<CompilationTimelineEvent.MethodRef>> refsByMember = new IdentityHashMap<>();

    MethodReferenceResolver(CompiledMethodsInfo methods) {
        Map<MethodKey, CompilationTimelineEvent.MethodRef> index = new HashMap<>();
        if (methods != null) {
            for (CompiledMethodInfo method : methods.getMethods()) {
                if (method == null) continue;

                index.putIfAbsent(keyOf(method), toMethodRef(method));
            }
        }
        this.refsBySignature = index;
    }

    private static MethodKey keyOf(CompiledMethodInfo method) {
        return new MethodKey(
            method.getClassSignature(),
            method.getMemberName(),
            method.getReturnTypeName(),
            copyOf(method.getParamTypeNames())
        );
    }

    private static MethodKey keyOf(IMetaMember member) {
        MetaClass metaClass = member.getMetaClass();
        String className = metaClass == null ? null : metaClass.getFullyQualifiedName();

        return new MethodKey(
            className,
            member.getMemberName(),
            member.getReturnTypeName(),
            copyOf(member.getParamTypeNames())
        );
    }

    private static CompilationTimelineEvent.MethodRef toMethodRef(CompiledMethodInfo method) {
        return CompilationTimelineEvent.MethodRef.builder()
            .methodId(method.getMethodId())
            .methodName(method.getMemberName())
            .signature(method.getClassSignature())
            .returnTypeName(method.getReturnTypeName())
            .paramTypeNames(method.getParamTypeNames())
            .build();
    }

    CompilationTimelineEvent.MethodRef resolve(IMetaMember member) {
        if (member == null || refsBySignature.isEmpty()) return null;

        return refsByMember.computeIfAbsent(member, this::lookup).orElse(null);
    }

    private static List<String> copyOf(String[] parameterTypes) {
        return parameterTypes == null ? List.of() : List.of(parameterTypes);
    }

    private Optional<CompilationTimelineEvent.MethodRef> lookup(IMetaMember member) {
        try {
            return Optional.ofNullable(refsBySignature.get(keyOf(member)));
        } catch (RuntimeException unresolvedMember) {
            return Optional.empty();
        }
    }

    private record MethodKey(String className, String memberName, String returnType, List<String> parameterTypes) {
    }
}
