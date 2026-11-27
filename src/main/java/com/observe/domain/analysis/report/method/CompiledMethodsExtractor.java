package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import lombok.extern.slf4j.Slf4j;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_COMPILER;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_COMPILE_KIND;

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

        String compilerName = compilation.getCompiledAttribute(ATTR_COMPILER);
        String compileKind = compilation.getCompiledAttribute(ATTR_COMPILE_KIND);
        int level = compilation.getLevel();

        CompilationEntry.CompilationTags tags =
            CompilationEntry.CompilationTags.builder()
                .taskQueued(toTagData(queued))
                .task(toTagData(task))
                .nmethod(toTagData(nMethod))
                .taskDone(toTagData(taskDone))
                .build();

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .compiler(Compiler.classify(compilerName))
            .compilationKind(CompilationKind.from(compileKind))
            .level(Level.fromValue(level).orElse(null))
            .tags(tags)
            .build();
    }

    private static CompilationEntry.TagData toTagData(Tag tag) {
        if (tag == null) return null;

        return CompilationEntry.TagData.builder()
            .tagName(tag.getName())
            .stampSeconds(TagValues.stampSeconds(tag))
            .attributes(new LinkedHashMap<>(tag.getAttributes()))
            .children(tag.getChildren().stream()
                .map(CompiledMethodsExtractor::toTagData)
                .collect(Collectors.toList()))
            .reconstructedXml(tag.toString())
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
            .thenComparing(method -> Objects.toString(method.getMemberName(), "")));

        return info;
    }
}
