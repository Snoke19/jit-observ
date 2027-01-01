package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.*;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodJson;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.infrastructure.jitlog.extract.PackageTraversal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompiledMethodsExtractor {

    public static CompiledMethodsInfo extract(IReadOnlyJITDataModel model) {
        Objects.requireNonNull(model, "model");

        CompiledMethodsInfo info = new CompiledMethodsInfo();
        PackageManager packageManager = model.getPackageManager();
        List<MetaClass> classes = PackageTraversal.classes(packageManager);

        List<CompiledMethodInfo> methods = classes.parallelStream()
            .flatMap(metaClass -> orEmpty(metaClass.getMetaMembers()).stream())
            .map(CompiledMethodsExtractor::toMethodMetadata)
            .filter(Objects::nonNull)
            .toList();

        methods.forEach(info::addMethod);
        info.sortMethods(byClassThenMember());

        return info;
    }

    private static Comparator<CompiledMethodInfo> byClassThenMember() {
        return Comparator
            .comparing((CompiledMethodInfo method) -> Objects.toString(method.getClassSignature(), ""))
            .thenComparing(method -> Objects.toString(method.getMemberName(), ""));
    }

    private static CompiledMethodInfo toMethodMetadata(IMetaMember member) {
        if (member == null) return null;

        List<Compilation> compilations = orEmpty(member.getCompilations());
        if (compilations.isEmpty()) return null;

        String classSignature = resolveClassSignature(member);

        List<CompilationEntry> entries = compilations.stream()
            .filter(Objects::nonNull)
            .map(CompilationEntryExtractor::toEntry)
            .toList();

        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .classSignature(classSignature)
            .memberName(member.getMemberName())
            .returnTypeName(member.getReturnTypeName())
            .paramTypeNames(member.getParamTypeNames())
            .modifiers(member.getModifierString())
            .constructor(member.isConstructor())
            .createdAt(Instant.now())
            .build();

        method.setCompilations(CompiledMethodJson.writeCompilations(entries));

        return method;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static String resolveClassSignature(IMetaMember member) {
        try {
            return member.getMetaClass() == null ? null : member.getMetaClass().getFullyQualifiedName();
        } catch (RuntimeException metadataOnlyMember) {
            log.warn("Could not read declaring class for member {}: {}", member.getMemberName(), metadataOnlyMember.getMessage());
            return null;
        }
    }
}
