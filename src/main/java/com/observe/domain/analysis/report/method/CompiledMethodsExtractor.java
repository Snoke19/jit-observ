package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.*;
import lombok.extern.slf4j.Slf4j;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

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
        Tag task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();
        Tag failure = task == null ? null : task.getFirstNamedChild("failure");

        boolean emitted = nMethod != null;
        boolean finished = taskDone != null;
        Boolean success = TagValues.bool(taskDone, "success");
        boolean failed = compilation.isFailed() || Boolean.FALSE.equals(success);
        Double queuedSeconds = TagValues.stampSeconds(queued);
        Double startSeconds = TagValues.stampSeconds(task);

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .compiler(TagValues.lower(firstNonNull(
                TagValues.string(nMethod, "compiler"),
                TagValues.string(queued, "compiler")))
            )
            .compilationKind(CompilationKind.from(firstNonNull(
                TagValues.string(nMethod, "compile_kind"),
                TagValues.string(queued, "compile_kind")))
            )
            .status(status(emitted, finished, failed, startSeconds, queuedSeconds))
            .level(firstNonNull(
                TagValues.integer(nMethod, "level"),
                TagValues.integer(queued, "level")))
            .osrBci(TagValues.integer(queued, "osr_bci"))
            .failureReason(TagValues.string(failure, "reason"))
            .nativeSize(TagValues.integer(taskDone, "nmsize"))
            .iicount(TagValues.longValue(queued, "iicount"))
            .queuedSeconds(queuedSeconds)
            .startSeconds(startSeconds)
            .emitSeconds(TagValues.stampSeconds(nMethod))
            .emitted(emitted)
            .finished(finished)
            .failed(failed)
            .success(success)
            .build();
    }

    /**
     * Classification of the compilation's facts, in precedence order: a failure
     * beats an emitted nmethod, which beats a finished task, which beats a
     * started task, which beats a mere queue entry.
     */
    private static CompilationStatus status(boolean emitted,
                                            boolean finished,
                                            boolean failed,
                                            Double startSeconds,
                                            Double queuedSeconds) {
        if (failed) return CompilationStatus.FAILED;
        if (emitted) return CompilationStatus.EMITTED;
        if (finished) return CompilationStatus.UNKNOWN;
        if (startSeconds != null) return CompilationStatus.COMPILING;
        if (queuedSeconds != null) return CompilationStatus.QUEUED;

        return null;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static <T> T firstNonNull(T first, T second) {
        return first != null ? first : second;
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
