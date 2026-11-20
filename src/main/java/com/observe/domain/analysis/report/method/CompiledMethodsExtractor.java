package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.compilation.CompilationUtil;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import lombok.extern.slf4j.Slf4j;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

/**
 * Reads the compiled-method part of a parsed JITWatch model into the report's
 * own model. This is the only place that knows both sides: it walks JITWatch's
 * package tree, keeps every member with at least one compilation (skipping
 * members JITWatch never compiled), flattens each compilation's tags into a
 * {@link CompilationEntry} and lets {@link CompiledMethodsInfo} aggregate the
 * counters. Members without bytecode are kept — their flags say so.
 */
@Slf4j
public final class CompiledMethodsExtractor {

    private final IReadOnlyJITDataModel model;

    public CompiledMethodsExtractor(ILogParser parser) {
        this.model = Objects.requireNonNull(parser, "parser").getModel();
    }

    /**
     * The member with all its compilations, or {@code null} when JITWatch
     * recorded none (or only empty entries).
     */
    private static CompiledMethodInfo toMethod(IMetaMember member, CompiledMethodsInfo info) {
        if (member == null) return null;

        List<Compilation> compilations = orEmpty(member.getCompilations());
        if (compilations.isEmpty()) return null;

        String classSignature = null;
        boolean hasClassBytecode = false;
        boolean missingClassDefinition = false;

        try {
            if (member.getMetaClass() != null) {
                classSignature = member.getMetaClass().getFullyQualifiedName();
                hasClassBytecode = member.getMetaClass().hasClassBytecode();
                missingClassDefinition = member.getMetaClass().isMissingDef();
            }
        } catch (RuntimeException metadataOnlyMember) {
            log.error("metadataOnlyMember: {}", metadataOnlyMember.getMessage(), metadataOnlyMember);
        }

        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .memberSignature(member.getFullyQualifiedMemberName())
            .classSignature(classSignature)
            .memberName(member.getMemberName())
            .returnTypeName(member.getReturnTypeName())
            .paramTypeNames(member.getParamTypeNames())
            .constructor(member.isConstructor())
            .compiled(member.isCompiled())
            .hasClassBytecode(hasClassBytecode)
            .missingClassDefinition(missingClassDefinition)
            .build();

        for (Compilation compilation : compilations) {
            if (compilation != null) {
                CompilationEntry entry = toEntry(compilation);
                method.addCompilation(entry);
                info.addCompilation(entry);
            }
        }

        return method.getCompilations().isEmpty() ? null : method;
    }

    private static CompilationEntry toEntry(Compilation compilation) {
        Tag nMethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();

        boolean emitted = nMethod != null;
        boolean finished = taskDone != null;
        Boolean success = TagValues.bool(taskDone, "success");
        boolean failed = compilation.isFailed() || Boolean.FALSE.equals(success);
        boolean staleTask = task != null && CompilationUtil.isStaleTask(task);

        String compilerName = compilation.getCompiledAttribute(ATTR_COMPILER);
        String compileKind = compilation.getCompiledAttribute(ATTR_COMPILE_KIND);
        int level = compilation.getLevel();
        Integer nmsize = TagValues.integer(taskDone, ATTR_NMSIZE);
        Long iicount = TagValues.longValue(queued, ATTR_IICOUNT);

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .compiler(Compiler.classify(compilerName, emitted, staleTask))
            .compilationKind(CompilationKind.from(compileKind))
            .status(CompilationStatus.classify(failed, emitted, finished, task != null, queued != null))
            .level(level == -1 ? null : level)
            .nativeSize(nmsize == null ? 0 : nmsize)
            .iicount(iicount)
            .queuedSeconds(TagValues.stampSeconds(queued))
            .startSeconds(TagValues.stampSeconds(task))
            .emitSeconds(TagValues.stampSeconds(nMethod))
            .emitted(emitted)
            .finished(finished)
            .failed(failed)
            .success(success)
            .build();
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    public CompiledMethodsInfo buildCompiledMethods() {
        CompiledMethodsInfo info = new CompiledMethodsInfo();

        PackageManager packageManager = model.getPackageManager();

        if (packageManager != null) {
            for (MetaPackage root : orEmpty(packageManager.getRootPackages())) {
                collect(root, info);
            }
        }

        info.getMethods().sort(Comparator
            .comparing((CompiledMethodInfo method) -> Objects.toString(method.getClassSignature(), ""))
            .thenComparing(method -> Objects.toString(method.getMemberSignature(), "")));

        return info;
    }

    private void collect(MetaPackage metaPackage, CompiledMethodsInfo info) {
        if (metaPackage == null) return;

        for (MetaClass metaClass : orEmpty(metaPackage.getPackageClasses())) {
            if (metaClass == null) continue;

            for (IMetaMember member : orEmpty(metaClass.getMetaMembers())) {
                CompiledMethodInfo method = toMethod(member, info);

                if (method != null) info.addMethod(method);
            }
        }

        for (MetaPackage child : orEmpty(metaPackage.getChildPackages())) {
            collect(child, info);
        }
    }
}
