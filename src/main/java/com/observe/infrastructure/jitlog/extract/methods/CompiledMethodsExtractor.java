package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.*;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodJson;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Slf4j
public final class CompiledMethodsExtractor {

    private final IReadOnlyJITDataModel model;
    private final ClassBytecodeResolver bytecodeResolver;

    public CompiledMethodsExtractor(IReadOnlyJITDataModel model, List<String> effectiveClassLocations) {
        this.model = Objects.requireNonNull(model, "model");
        this.bytecodeResolver = new ClassBytecodeResolver(effectiveClassLocations);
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

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    public CompiledMethodsInfo extract() {
        CompiledMethodsInfo info = new CompiledMethodsInfo();

        PackageManager packageManager = model.getPackageManager();

        if (packageManager != null) {
            for (MetaPackage root : orEmpty(packageManager.getRootPackages())) {
                collect(root, info);
            }
        }

        info.sortMethods(Comparator
            .comparing((CompiledMethodInfo method) -> Objects.toString(method.getClassSignature(), ""))
            .thenComparing(method -> Objects.toString(method.getMemberName(), "")));

        return info;
    }

    private void collect(MetaPackage metaPackage, CompiledMethodsInfo info) {
        if (metaPackage == null) return;

        for (MetaClass metaClass : orEmpty(metaPackage.getPackageClasses())) {
            if (metaClass == null) continue;

            for (IMetaMember member : orEmpty(metaClass.getMetaMembers())) {
                CompiledMethodInfo method = toMethod(member);

                if (method != null) {
                    info.addMethod(method);
                }
            }
        }

        for (MetaPackage child : orEmpty(metaPackage.getChildPackages())) {
            collect(child, info);
        }
    }

    private CompiledMethodInfo toMethod(IMetaMember member) {
        if (member == null) return null;

        List<Compilation> compilations = orEmpty(member.getCompilations());
        if (compilations.isEmpty()) return null;

        String classSignature = resolveClassSignature(member);
        BytecodeMetrics metrics = resolveBytecodeMetrics(member, classSignature);

        List<CompilationEntry> entries = compilations.stream()
            .filter(Objects::nonNull)
            .map(CompilationEntryExtractor::toEntry)
            .toList();

        CompiledMethodInfo method = buildMethodInfo(member, classSignature, metrics);
        method.setCompilations(CompiledMethodJson.writeCompilations(entries));

        return method;
    }

    private String resolveClassSignature(IMetaMember member) {
        try {
            return member.getMetaClass() == null ? null : member.getMetaClass().getFullyQualifiedName();
        } catch (RuntimeException metadataOnlyMember) {
            log.warn("Could not read declaring class for member {}: {}", member.getMemberName(), metadataOnlyMember.getMessage());
            return null;
        }
    }

    private BytecodeMetrics resolveBytecodeMetrics(IMetaMember member, String classSignature) {
        return BytecodeMetrics.from(bytecodeResolver.resolve(member, classSignature));
    }
}
