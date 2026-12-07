package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.model.bytecode.LineTable;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.JitWatchBytecodeCheck;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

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
    private final List<String> classLocations;
    private final Map<String, Boolean> classLocationCache = new HashMap<>();
    private final Map<String, Set<String>> archiveClassEntries = new HashMap<>();

    public CompiledMethodsExtractor(ILogParser parser) {
        ILogParser source = Objects.requireNonNull(parser, "parser");
        this.model = source.getModel();

        JITWatchConfig config = source.getConfig();
        this.classLocations = config == null ? List.of() : config.getAllClassLocations();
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

        MemberBytecode bytecode = null;
        if (isInClassLocations(classSignature)) {
            JitWatchBytecodeCheck.Result result = JitWatchBytecodeCheck.lookup(model, member, classLocations);

            if (result.isAvailable()) {
                bytecode = result.bytecode();
            } else {
                log.debug("No bytecode for {}.{}: {}", classSignature, member.getMemberName(), result.status());
            }
        }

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
                method.addCompilation(toEntry(compilation));
            }
        }

        return method;
    }

    /**
     * JITWatch can load any class the parser saw, including JDK classes. Only
     * classes present in the configured or parsed class locations are worth
     * decoding; javap for every JDK class would make uploads needlessly slow.
     * A location can be a directory or a jar.
     */
    private boolean isInClassLocations(String className) {
        if (className == null || classLocations.isEmpty()) {
            return false;
        }

        return classLocationCache.computeIfAbsent(className, this::classFileExists);
    }

    private boolean classFileExists(String className) {
        String relativePath = className.replace('.', '/') + ".class";

        for (String location : classLocations) {
            File file = new File(location);

            if (file.isDirectory()) {
                if (new File(file, relativePath).isFile()) {
                    return true;
                }
            } else if (file.isFile() && archiveClassEntries(file).contains(relativePath)) {
                return true;
            }
        }

        return false;
    }

    private Set<String> archiveClassEntries(File archive) {
        return archiveClassEntries.computeIfAbsent(archive.getPath(), path -> {
            Set<String> entries = new HashSet<>();

            try (ZipFile zip = new ZipFile(archive)) {
                Enumeration<? extends ZipEntry> iterator = zip.entries();

                while (iterator.hasMoreElements()) {
                    String entry = iterator.nextElement().getName();
                    if (entry.endsWith(".class")) {
                        entries.add(entry);
                    }
                }
            } catch (IOException e) {
                log.warn("Could not read class entries from {}: {}", archive, e.getMessage());
            }

            return entries;
        });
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
