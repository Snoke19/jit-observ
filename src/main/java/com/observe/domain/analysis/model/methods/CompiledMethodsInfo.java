package com.observe.domain.analysis.model.methods;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AccessLevel;
import lombok.Getter;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Mutable only through {@link #addMethod} and {@link #sortMethods} — every
 * other caller gets a read-only view via {@link #getMethods()}, so a once-built
 * report can't be altered after {@code CompiledMethodsExtractor} assembles it.
 */
@Getter
public class CompiledMethodsInfo {

    @Getter(AccessLevel.NONE)
    private final List<CompiledMethodInfo> methods = new ArrayList<>();

    public static CompiledMethodsInfo of(List<CompiledMethodInfo> methods) {
        Objects.requireNonNull(methods, "methods");

        CompiledMethodsInfo view = new CompiledMethodsInfo();
        methods.forEach(view::addMethod);
        return view;
    }

    public List<CompiledMethodInfo> getMethods() {
        return Collections.unmodifiableList(methods);
    }

    public void addMethod(CompiledMethodInfo method) {
        if (method != null) {
            methods.add(method);
        }
    }

    public void sortMethods(Comparator<CompiledMethodInfo> comparator) {
        methods.sort(comparator);
    }

    @JsonIgnore
    public int getCompiledMemberCount() {
        return (int) methods.stream()
            .filter(CompiledMethodInfo::isEmitted)
            .count();
    }

    @JsonIgnore
    public int getCompilationCount() {
        return allEntries().size();
    }

    @JsonIgnore
    public int getEmittedCount() {
        return (int) allEntries().stream()
            .filter(CompilationEntry::isEmitted)
            .count();
    }

    @JsonIgnore
    public int getFailedCount() {
        return (int) allEntries().stream()
            .filter(CompilationEntry::isTaskFailed)
            .count();
    }

    @JsonIgnore
    public int getStaleCount() {
        return (int) allEntries().stream()
            .filter(CompilationEntry::isStale)
            .count();
    }

    @JsonIgnore
    public long getNativeBytesKnown() {
        return allEntries().stream()
            .map(CompilationEntry::getNativeSize)
            .filter(Objects::nonNull)
            .mapToLong(Long::longValue)
            .sum();
    }

    @JsonIgnore
    public Map<Compiler, Long> getCompilers() {
        return allEntries().stream()
            .filter(data -> !data.isC2n())
            .map(CompilationEntry::getCompiler)
            .filter(Objects::nonNull)
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    @JsonIgnore
    public Map<CompilationKind, Long> getCompilationKinds() {
        return allEntries().stream()
            .map(CompilationEntry::getCompilationKind)
            .filter(Objects::nonNull)
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    @JsonIgnore
    public Map<Level, Long> getLevelsCount() {
        return allEntries().stream()
            .map(CompilationEntry::getLevel)
            .filter(Objects::nonNull)
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    private List<CompilationEntry> allEntries() {
        return methods.stream()
            .flatMap(method -> method.getCompilations().stream())
            .toList();
    }
}
