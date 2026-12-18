package com.observe.domain.compiled_methods.model;

/**
 * One emitted compilation of a method, reduced to the pair the methods list
 * groups by. Part of the persisted report; the API DTO carries the same shape.
 */
public record CompilerCompilationCount(Compiler compiler, CompilationKind compilationKind) {
}
