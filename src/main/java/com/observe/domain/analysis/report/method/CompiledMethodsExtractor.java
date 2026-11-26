package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.compilation.CompilationUtil;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

/**
 * Reads the compiled-method part of a parsed JITWatch model into the report's
 * own model. This is the only place that knows both sides: it walks JITWatch's
 * package tree, keeps every member with at least one compilation (skipping
 * members JITWatch never compiled) and flattens each compilation's tags into a
 * {@link CompilationEntry}. Members without bytecode are kept — their flags say
 * so.
 */
@Slf4j
public final class CompiledMethodsExtractor {

    private final IReadOnlyJITDataModel model;

    public CompiledMethodsExtractor(ILogParser parser) {
        this.model = Objects.requireNonNull(parser, "parser").getModel();
    }

    private static CompiledMethodInfo toMethod(IMetaMember member) {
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
            log.error("metadataOnlyMember: {}", metadataOnlyMember.getMessage(), metadataOnlyMember);
        }

        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .methodId(UUID.randomUUID())
            .classSignature(classSignature)
            .memberName(member.getMemberName())
            .returnTypeName(member.getReturnTypeName())
            .paramTypeNames(member.getParamTypeNames())
            .build();

        for (Compilation compilation : compilations) {
            if (compilation != null) {
                method.addCompilation(toEntry(compilation));
            }
        }

        return method.getCompilations().isEmpty() ? null : method;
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
                    info.getMethods().add(method);
                }
            }
        }

        for (MetaPackage child : orEmpty(metaPackage.getChildPackages())) {
            collect(child, info);
        }
    }

    private static CompilationEntry toEntry(Compilation compilation) {
        Tag nMethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();

        Boolean success = TagValues.bool(taskDone, "success");
        boolean staleTask = task != null && CompilationUtil.isStaleTask(task);

        // JitWatch's Compilation.isFailed() is true when a <failure/> child is present
        // on the task — i.e. a raw structural fact, not a verdict.
        boolean hasFailureTag = compilation.isFailed();

        String compilerName = compilation.getCompiledAttribute(ATTR_COMPILER);
        String compileKind = compilation.getCompiledAttribute(ATTR_COMPILE_KIND);
        int level = compilation.getLevel();
        Integer nmsize = TagValues.integer(taskDone, ATTR_NMSIZE);
        Long iicount = TagValues.longValue(queued, ATTR_IICOUNT);

        Double queuedSeconds = TagValues.stampSeconds(queued);
        Double startSeconds = TagValues.stampSeconds(task);
        Double emitSeconds = TagValues.stampSeconds(nMethod);

        Double lastEventAtMs = maxTimestamp(queuedSeconds, startSeconds, emitSeconds);

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .compiler(Compiler.classify(compilerName))
            .compilationKind(CompilationKind.from(compileKind))
            .level(Level.fromValue(level).orElse(null))
            .nativeSize(nmsize)
            .iicount(iicount)
            .queuedSeconds(queuedSeconds)
            .startSeconds(startSeconds)
            .emitSeconds(emitSeconds)
            .lastEventAtMs(lastEventAtMs)
            .emitted(nMethod != null)
            .hasTaskTag(task != null)
            .hasNMethodTag(nMethod != null)
            .finished(taskDone != null)
            .hasFailureTag(hasFailureTag)
            .stale(staleTask)
            .success(success)
            .build();
    }

    private static Double maxTimestamp(Double... timestamps) {
        OptionalDouble max = Arrays.stream(timestamps)
            .filter(Objects::nonNull)
            .mapToDouble(Double::doubleValue)
            .max();

        return max.isPresent() ? max.getAsDouble() : null;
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
            .thenComparing(method -> Objects.toString(method.getMemberName(), "")));

        return info;
    }
}
