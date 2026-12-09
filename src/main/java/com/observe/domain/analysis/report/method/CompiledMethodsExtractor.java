package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.model.bytecode.LineTable;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.CompiledMethodInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import lombok.extern.slf4j.Slf4j;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Reads the compiled-method part of a parsed JITWatch model into the report's
 * own model. This is the only place that knows both sides: it walks JITWatch's
 * package tree and keeps every member with at least one compilation (skipping
 * members JITWatch never compiled), delegating bytecode lookup to
 * {@link ClassBytecodeResolver} and tag-to-entry mapping to
 * {@link CompilationEntryMapper}.
 */
@Slf4j
public final class CompiledMethodsExtractor {

    private final IReadOnlyJITDataModel model;
    private final ClassBytecodeResolver bytecodeResolver;

    public CompiledMethodsExtractor(ILogParser parser) {
        ILogParser source = Objects.requireNonNull(parser, "parser");
        this.model = source.getModel();

        JITWatchConfig config = source.getConfig();
        List<String> classLocations = config == null ? List.of() : config.getAllClassLocations();
        this.bytecodeResolver = new ClassBytecodeResolver(model, classLocations);
    }

    public CompiledMethodsInfo buildCompiledMethods() {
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
        if (metaPackage == null) {
            return;
        }

        for (MetaClass metaClass : orEmpty(metaPackage.getPackageClasses())) {
            if (metaClass == null) {
                continue;
            }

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
        if (member == null) {
            return null;
        }

        List<Compilation> compilations = orEmpty(member.getCompilations());
        if (compilations.isEmpty()) {
            return null;
        }

        String classSignature = null;

        try {
            if (member.getMetaClass() != null) {
                classSignature = member.getMetaClass().getFullyQualifiedName();
            }
        } catch (RuntimeException metadataOnlyMember) {
            log.warn("Could not read declaring class for member {}: {}", member.getMemberName(), metadataOnlyMember.getMessage());
        }

        MemberBytecode bytecode = bytecodeResolver.resolve(member, classSignature);

        Integer bytecodeSizeBytes = null;
        Integer bytecodeInstructionCount = null;
        Integer exceptionHandlerCount = null;
        Integer lineTableEntryCount = null;
        Integer firstSourceLine = null;
        Integer lastSourceLine = null;

        if (bytecode != null) {
            bytecodeSizeBytes = bytecode.size();

            bytecodeInstructionCount = bytecode.getInstructions() == null ? null : bytecode.getInstructions().size();
            exceptionHandlerCount = bytecode.getExceptionTable() == null ? null : bytecode.getExceptionTable().size();

            LineTable lineTable = bytecode.getLineTable();
            if (lineTable != null) {
                lineTableEntryCount = lineTable.size();

                int[] sourceRange = lineTable.getSourceRange();
                if (sourceRange != null
                    && sourceRange.length >= 2
                    && sourceRange[0] > 0
                    && sourceRange[1] > 0) {
                    firstSourceLine = sourceRange[0];
                    lastSourceLine = sourceRange[1];
                }
            }
        }

        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .classSignature(classSignature)
            .memberName(member.getMemberName())
            .returnTypeName(member.getReturnTypeName())
            .paramTypeNames(member.getParamTypeNames())
            .modifiers(member.getModifierString())
            .constructor(member.isConstructor())
            .bytecodeSizeBytes(bytecodeSizeBytes)
            .bytecodeInstructionCount(bytecodeInstructionCount)
            .exceptionHandlerCount(exceptionHandlerCount)
            .lineTableEntryCount(lineTableEntryCount)
            .firstSourceLine(firstSourceLine)
            .lastSourceLine(lastSourceLine)
            .build();

        for (Compilation compilation : compilations) {
            if (compilation != null) {
                method.addCompilation(CompilationEntryMapper.toEntry(compilation));
            }
        }

        return method;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
