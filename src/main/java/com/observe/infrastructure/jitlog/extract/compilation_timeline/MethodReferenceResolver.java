package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.IMetaMember;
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

                String[] parameterTypes = method.getParamTypeNames();
                MethodKey key = new MethodKey(
                    method.getClassSignature(),
                    method.getMemberName(),
                    method.getReturnTypeName(),
                    copyOf(parameterTypes)
                );

                index.putIfAbsent(key, CompilationTimelineEvent.MethodRef.builder()
                    .methodId(method.getMethodId())
                    .methodName(method.getMemberName())
                    .signature(method.getClassSignature())
                    .returnTypeName(method.getReturnTypeName())
                    .paramTypeNames(method.getParamTypeNames())
                    .build());
            }
        }
        this.refsBySignature = index;
    }

    private static List<String> copyOf(String[] parameterTypes) {
        return parameterTypes == null ? List.of() : List.of(parameterTypes);
    }

    CompilationTimelineEvent.MethodRef resolve(IMetaMember member) {
        if (member == null || refsBySignature.isEmpty()) return null;

        return refsByMember.computeIfAbsent(member, this::lookup).orElse(null);
    }

    private Optional<CompilationTimelineEvent.MethodRef> lookup(IMetaMember member) {
        try {
            String className = member.getMetaClass() == null ? null : member.getMetaClass().getFullyQualifiedName();
            String[] parameterTypes = member.getParamTypeNames();

            MethodKey key = new MethodKey(
                className,
                member.getMemberName(),
                member.getReturnTypeName(),
                copyOf(parameterTypes)
            );

            return Optional.ofNullable(refsBySignature.get(key));
        } catch (RuntimeException unresolvedMember) {
            return Optional.empty();
        }
    }

    private record MethodKey(
        String className,
        String memberName,
        String returnType,
        List<String> parameterTypes
    ) {
    }
}
