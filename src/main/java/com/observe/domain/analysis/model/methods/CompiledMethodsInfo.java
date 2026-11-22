package com.observe.domain.analysis.model.methods;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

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
    public int getUnfinishedCount() {
        return (int) allEntries().stream()
            .filter(CompilationEntry::isUnfinished)
            .count();
    }

    @JsonIgnore
    public int getOsrCount() {
        return (int) allEntries().stream()
            .filter(CompilationEntry::isOsr)
            .count();
    }

    @JsonIgnore
    public int getC1Count() {
        return (int) allEntries().stream()
            .filter(entry -> !entry.isC2n() && entry.getCompiler() == Compiler.C1)
            .count();
    }

    @JsonIgnore
    public int getC2Count() {
        return (int) allEntries().stream()
            .filter(entry -> !entry.isC2n() && entry.getCompiler() == Compiler.C2)
            .count();
    }

    @JsonIgnore
    public int getC2nCount() {
        return (int) allEntries().stream()
            .filter(CompilationEntry::isC2n)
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

    private List<CompilationEntry> allEntries() {
        return methods.stream()
            .flatMap(method -> method.getCompilations().stream())
            .toList();
    }
}
