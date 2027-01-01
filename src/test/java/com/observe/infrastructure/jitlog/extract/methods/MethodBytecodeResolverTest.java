package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.loader.BytecodeLoader;
import com.chrisnewland.jitwatch.model.MemberSignatureParts;
import com.chrisnewland.jitwatch.model.bytecode.*;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.infrastructure.jitlog.extract.methods.records.BytecodeMetrics;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MethodBytecodeResolverTest {

    private static CompiledMethodInfo method() {
        return CompiledMethodInfo.builder()
            .classSignature("com.example.Foo")
            .memberName("bar")
            .returnTypeName("java.lang.String")
            .paramTypeNames(new String[]{"int"})
            .build();
    }

    private static MemberSignatureParts parts(String owner, String name, String returnType, String... params) {
        MemberSignatureParts parts = mock(MemberSignatureParts.class);
        when(parts.getFullyQualifiedClassName()).thenReturn(owner);
        when(parts.getMemberName()).thenReturn(name);
        when(parts.getReturnType()).thenReturn(returnType);
        when(parts.getParamTypes()).thenReturn(List.of(params));
        when(parts.applyGenericSubstitutionsForClassLoading(anyString()))
            .thenAnswer(invocation -> invocation.getArgument(0));
        return parts;
    }

    private static MemberBytecode memberBytecode(MemberSignatureParts parts, int size, int instructions) {
        MemberBytecode bytecode = mock(MemberBytecode.class);
        when(bytecode.getMemberSignatureParts()).thenReturn(parts);
        when(bytecode.size()).thenReturn(size);
        when(bytecode.getInstructions()).thenReturn(
            java.util.stream.IntStream.range(0, instructions)
                .mapToObj(i -> mock(BytecodeInstruction.class))
                .toList());

        ExceptionTable exceptionTable = mock(ExceptionTable.class);
        when(exceptionTable.size()).thenReturn(2);
        when(bytecode.getExceptionTable()).thenReturn(exceptionTable);

        LineTable lineTable = mock(LineTable.class);
        when(lineTable.size()).thenReturn(3);
        when(lineTable.getSourceRange()).thenReturn(new int[]{10, 20});
        when(bytecode.getLineTable()).thenReturn(lineTable);
        return bytecode;
    }

    private static ClassBC classBytecode(MemberBytecode... members) {
        ClassBC classBC = mock(ClassBC.class);
        when(classBC.getMemberBytecodeList()).thenReturn(List.of(members));
        return classBC;
    }

    @Test
    void returns_none_without_loading_when_method_or_class_locations_are_missing() {
        try (MockedStatic<BytecodeLoader> loader = mockStatic(BytecodeLoader.class)) {
            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenThrow(new AssertionError("Bytecode must not be loaded"));

            assertThat(MethodBytecodeResolver.resolve(null, List.of("/classes")))
                .isEqualTo(BytecodeMetrics.none());
            assertThat(MethodBytecodeResolver.resolve(method(), null))
                .isEqualTo(BytecodeMetrics.none());
            assertThat(MethodBytecodeResolver.resolve(method(), List.of()))
                .isEqualTo(BytecodeMetrics.none());

            CompiledMethodInfo blankSignature = method();
            blankSignature.setClassSignature(" ");
            assertThat(MethodBytecodeResolver.resolve(blankSignature, List.of("/classes")))
                .isEqualTo(BytecodeMetrics.none());
        }
    }

    @Test
    void returns_none_when_loader_returns_null_or_throws() {
        try (MockedStatic<BytecodeLoader> loader = mockStatic(BytecodeLoader.class)) {
            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenReturn(null);

            assertThat(MethodBytecodeResolver.resolve(method(), List.of("/classes")))
                .isEqualTo(BytecodeMetrics.none());

            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenThrow(new RuntimeException("boom"));

            assertThat(MethodBytecodeResolver.resolve(method(), List.of("/classes")))
                .isEqualTo(BytecodeMetrics.none());
        }
    }

    @Test
    void returns_metrics_for_the_matching_method() {
        MemberSignatureParts matching = parts("com.example.Foo", "bar", "java.lang.String", "int");
        MemberSignatureParts otherOverload = parts("com.example.Foo", "bar", "java.lang.String", "long");
        MemberBytecode expected = memberBytecode(matching, 21, 8);
        MemberBytecode other = memberBytecode(otherOverload, 99, 99);
        ClassBC classBC = classBytecode(other, expected);

        try (MockedStatic<BytecodeLoader> loader = mockStatic(BytecodeLoader.class)) {
            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenReturn(classBC);

            BytecodeMetrics metrics = MethodBytecodeResolver.resolve(method(), List.of("/classes"));

            assertThat(metrics).isEqualTo(new BytecodeMetrics(21, 8, 2, 3, 10, 20));
        }
    }

    @Test
    void returns_none_when_multiple_methods_match_the_signature() {
        MemberSignatureParts first = parts("com.example.Foo", "bar", "java.lang.String", "int");
        MemberSignatureParts duplicate = parts("com.example.Foo", "bar", "java.lang.String", "int");
        MemberBytecode firstBytecode = memberBytecode(first, 21, 8);
        MemberBytecode duplicateBytecode = memberBytecode(duplicate, 42, 16);
        ClassBC classBC = classBytecode(firstBytecode, duplicateBytecode);

        try (MockedStatic<BytecodeLoader> loader = mockStatic(BytecodeLoader.class)) {
            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenReturn(classBC);

            assertThat(MethodBytecodeResolver.resolve(method(), List.of("/classes")))
                .isEqualTo(BytecodeMetrics.none());
        }
    }
}
