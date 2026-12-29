package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.loader.BytecodeLoader;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.model.bytecode.ClassBC;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodJson;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.infrastructure.jitlog.extract.methods.records.BytecodeMetrics;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchProcessLock;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompiledMethodsExtractor {

    private static final boolean CACHE_BYTECODE = true;

    public static CompiledMethodsInfo extract(IReadOnlyJITDataModel model, List<String> effectiveClassLocations) {
        Objects.requireNonNull(model, "model");

        List<String> classLocations = effectiveClassLocations == null ? List.of() : List.copyOf(effectiveClassLocations);

        CompiledMethodsInfo info = new CompiledMethodsInfo();
        PackageManager packageManager = model.getPackageManager();

        if (packageManager != null) {
            for (MetaPackage root : orEmpty(packageManager.getRootPackages())) {
                collect(root, classLocations).forEach(info::addMethod);
            }
        }

        info.sortMethods(Comparator
            .comparing((CompiledMethodInfo method) -> Objects.toString(method.getClassSignature(), ""))
            .thenComparing(method -> Objects.toString(method.getMemberName(), "")));

        return info;
    }

    private static List<CompiledMethodInfo> collect(MetaPackage metaPackage, List<String> classLocations) {
        if (metaPackage == null) return List.of();

        List<CompiledMethodInfo> result = new ArrayList<>();

        for (MetaClass metaClass : orEmpty(metaPackage.getPackageClasses())) {
            if (metaClass == null) continue;

            for (IMetaMember member : orEmpty(metaClass.getMetaMembers())) {
                CompiledMethodInfo method = toMethod(member, classLocations);
                if (method != null) {
                    result.add(method);
                }
            }
        }

        for (MetaPackage child : orEmpty(metaPackage.getChildPackages())) {
            result.addAll(collect(child, classLocations));
        }

        return result;
    }

    private static CompiledMethodInfo toMethod(IMetaMember member, List<String> classLocations) {
        if (member == null) return null;

        List<Compilation> compilations = orEmpty(member.getCompilations());
        if (compilations.isEmpty()) return null;

        String classSignature = resolveClassSignature(member);
        BytecodeMetrics metrics = BytecodeMetrics.from(resolveMemberBytecode(member, classSignature, classLocations));

        List<CompilationEntry> entries = compilations.stream()
            .filter(Objects::nonNull)
            .map(CompilationEntryExtractor::toEntry)
            .toList();

        CompiledMethodInfo method = buildMethodInfo(member, classSignature, metrics);
        method.setCompilations(CompiledMethodJson.writeCompilations(entries));

        return method;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static CompiledMethodInfo buildMethodInfo(IMetaMember member, String classSignature, BytecodeMetrics metrics) {
        return CompiledMethodInfo.builder()
            .classSignature(classSignature)
            .memberName(member.getMemberName())
            .returnTypeName(member.getReturnTypeName())
            .paramTypeNames(member.getParamTypeNames())
            .modifiers(member.getModifierString())
            .constructor(member.isConstructor())
            .bytecodeSizeBytes(metrics.sizeBytes())
            .bytecodeInstructionCount(metrics.instructionCount())
            .exceptionHandlerCount(metrics.exceptionHandlerCount())
            .lineTableEntryCount(metrics.lineTableEntryCount())
            .firstSourceLine(metrics.firstSourceLine())
            .lastSourceLine(metrics.lastSourceLine())
            .createdAt(Instant.now())
            .build();
    }

    private static String resolveClassSignature(IMetaMember member) {
        try {
            return member.getMetaClass() == null ? null : member.getMetaClass().getFullyQualifiedName();
        } catch (RuntimeException metadataOnlyMember) {
            log.warn("Could not read declaring class for member {}: {}", member.getMemberName(), metadataOnlyMember.getMessage());
            return null;
        }
    }

    private static MemberBytecode resolveMemberBytecode(IMetaMember member, String classSignature, List<String> classLocations) {
        if (classSignature == null || classLocations.isEmpty()) {
            return null;
        }

        try {
            ClassBC classBytecode = JitWatchProcessLock.call(
                () -> BytecodeLoader.fetchBytecodeForClass(classLocations, classSignature, CACHE_BYTECODE)
            );

            return classBytecode == null ? null : classBytecode.getMemberBytecode(member);
        } catch (RuntimeException e) {
            log.warn("Could not resolve bytecode for class {}", classSignature, e);
            return null;
        }
    }
}
