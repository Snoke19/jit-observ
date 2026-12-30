package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.MetaClass;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.parser.CompilationTimelineEvent;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

public class MethodReferenceResolverTest {

    private static final String CLASS_NAME = "example.Sample";
    private static final String MEMBER_NAME = "work";
    private static final String RETURN_TYPE = "int";
    private static final String[] PARAMS = {"int"};

    @Test
    void method_resolution_is_cached_per_member_instance_across_multiple_calls() {
        UUID methodId = UUID.randomUUID();
        IMetaMember member = member();
        MethodReferenceResolver resolver = new MethodReferenceResolver(defaultMethods(methodId));

        CompilationTimelineEvent.MethodRef first = resolver.resolve(member);
        CompilationTimelineEvent.MethodRef second = resolver.resolve(member);

        assertThat(first.getMethodId()).isEqualTo(methodId);
        assertThat(second.getMethodId()).isEqualTo(methodId);
        verify(member, atMostOnce()).getMetaClass();
        verify(member, atMostOnce()).getMemberName();
        verify(member, atMostOnce()).getReturnTypeName();
        verify(member, atMostOnce()).getParamTypeNames();
        assertThat(first.getMethodName()).isEqualTo(MEMBER_NAME);
        assertThat(first.getSignature()).isEqualTo(CLASS_NAME);
        assertThat(first.getReturnTypeName()).isEqualTo(RETURN_TYPE);
        assertThat(first.getParamTypeNames()).containsExactly(PARAMS);
    }

    @Test
    void returns_null_when_methods_are_null_empty_or_member_is_null() {
        IMetaMember member = member();

        assertThat(new MethodReferenceResolver(null).resolve(member)).isNull();
        assertThat(new MethodReferenceResolver(methods()).resolve(member)).isNull();
        assertThat(new MethodReferenceResolver(defaultMethods(UUID.randomUUID())).resolve(null)).isNull();
        verifyNoInteractions(member);
    }

    @Test
    void skips_null_method_entries_and_keeps_first_entry_for_duplicate_signatures() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        CompiledMethodsInfo info = mock(CompiledMethodsInfo.class);
        when(info.getMethods()).thenReturn(Arrays.asList(null, method(firstId), method(secondId)));

        MethodReferenceResolver resolver = new MethodReferenceResolver(info);

        assertThat(resolver.resolve(member()).getMethodId()).isEqualTo(firstId);
    }

    @Test
    void matches_null_declaring_class_and_treats_null_params_as_empty() {
        UUID methodId = UUID.randomUUID();
        CompiledMethodInfo entry = CompiledMethodInfo.builder()
            .methodId(methodId)
            .classSignature(null)
            .memberName(MEMBER_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(null)
            .build();

        IMetaMember member = mock(IMetaMember.class);
        when(member.getMetaClass()).thenReturn(null);
        when(member.getMemberName()).thenReturn(MEMBER_NAME);
        when(member.getReturnTypeName()).thenReturn(RETURN_TYPE);
        when(member.getParamTypeNames()).thenReturn(new String[0]);

        MethodReferenceResolver resolver = new MethodReferenceResolver(methods(entry));

        assertThat(resolver.resolve(member).getMethodId()).isEqualTo(methodId);
    }

    @Test
    void returns_null_for_mismatched_signature_and_caches_miss() {
        MethodReferenceResolver resolver = new MethodReferenceResolver(defaultMethods(UUID.randomUUID()));
        IMetaMember differentParams = member();
        when(differentParams.getParamTypeNames()).thenReturn(new String[]{"long"});

        assertThat(resolver.resolve(differentParams)).isNull();
        assertThat(resolver.resolve(differentParams)).isNull();
        verify(differentParams, atMostOnce()).getMetaClass();
    }

    @Test
    void returns_null_and_caches_when_member_lookup_throws() {
        MethodReferenceResolver resolver = new MethodReferenceResolver(defaultMethods(UUID.randomUUID()));
        IMetaMember broken = mock(IMetaMember.class);
        when(broken.getMetaClass()).thenThrow(new RuntimeException("metadata only"));

        assertThat(resolver.resolve(broken)).isNull();
        assertThat(resolver.resolve(broken)).isNull();
        verify(broken, atMostOnce()).getMetaClass();
    }

    private static CompiledMethodsInfo defaultMethods(UUID methodId) {
        return methods(method(methodId));
    }

    private static CompiledMethodInfo method(UUID methodId) {
        return CompiledMethodInfo.builder()
            .methodId(methodId)
            .classSignature(CLASS_NAME)
            .memberName(MEMBER_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(PARAMS)
            .build();
    }

    private static CompiledMethodsInfo methods(CompiledMethodInfo... methods) {
        return CompiledMethodsInfo.of(List.of(methods));
    }

    private static IMetaMember member() {
        MetaClass metaClass = mock(MetaClass.class);
        when(metaClass.getFullyQualifiedName()).thenReturn(CLASS_NAME);

        IMetaMember member = mock(IMetaMember.class);
        when(member.getMetaClass()).thenReturn(metaClass);
        when(member.getMemberName()).thenReturn(MEMBER_NAME);
        when(member.getReturnTypeName()).thenReturn(RETURN_TYPE);
        when(member.getParamTypeNames()).thenReturn(PARAMS);
        return member;
    }
}
