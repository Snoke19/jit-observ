package com.observe.domain.analysis.model.methods;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Data
@NoArgsConstructor
public class CompiledMethodsInfo {

    private final List<CompiledMethodInfo> methods = new ArrayList<>();

    public static CompiledMethodsInfo of(List<CompiledMethodInfo> methods) {
        Objects.requireNonNull(methods, "methods");

        CompiledMethodsInfo view = new CompiledMethodsInfo();
        view.getMethods().addAll(methods);
        return view;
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
            .filter(CompilationEntry::isFailed)
            .count();
    }

    @JsonIgnore
    public long getNativeBytesKnown() {
        return allEntries().stream()
            .map(CompilationEntry::getNativeSize)
            .filter(Objects::nonNull)
            .mapToLong(Integer::longValue)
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
