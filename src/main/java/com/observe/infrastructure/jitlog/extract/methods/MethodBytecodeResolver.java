package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.loader.BytecodeLoader;
import com.chrisnewland.jitwatch.model.MemberSignatureParts;
import com.chrisnewland.jitwatch.model.bytecode.ClassBC;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.infrastructure.jitlog.extract.methods.records.BytecodeMetrics;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchProcessLock;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Objects;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MethodBytecodeResolver {

    private static final boolean CACHE_SOURCE_MAPPINGS = false;

    public static BytecodeMetrics resolve(CompiledMethodInfo method, List<String> classLocations) {
        if (method == null
            || isBlank(method.getClassSignature())
            || isBlank(method.getMemberName())
            || classLocations == null
            || classLocations.isEmpty()) {
            log.debug("Skipping bytecode resolution for {}#{}: missing signature or class locations",
                method == null ? null : method.getClassSignature(),
                method == null ? null : method.getMemberName());
            return BytecodeMetrics.none();
        }

        List<String> locations = List.copyOf(classLocations);

        // Only the actual JITWatch fetch is non-thread-safe; the lock stays
        // scoped to that call so finding/erasure-matching the member runs
        // outside it and doesn't block other concurrent resolve() calls.
        ClassBC classBytecode;
        try {
            classBytecode = JitWatchProcessLock.call(() ->
                BytecodeLoader.fetchBytecodeForClass(locations, method.getClassSignature(), CACHE_SOURCE_MAPPINGS));
        } catch (RuntimeException e) {
            log.warn("Could not resolve bytecode metrics for {}#{}",
                method.getClassSignature(), method.getMemberName(), e);
            return BytecodeMetrics.none();
        }

        if (classBytecode == null) {
            return BytecodeMetrics.none();
        }

        return findMatch(method, classBytecode);
    }

    private static BytecodeMetrics findMatch(CompiledMethodInfo method, ClassBC classBytecode) {
        MemberBytecode match = null;

        for (MemberBytecode candidate : orEmpty(classBytecode.getMemberBytecodeList())) {
            if (candidate == null || candidate.getMemberSignatureParts() == null) {
                continue;
            }

            if (!matches(method, candidate.getMemberSignatureParts())) {
                continue;
            }

            // Avoid silently selecting the wrong overload if the stored signature
            // is incomplete or cannot distinguish two bytecode methods.
            if (match != null) {
                log.warn("Ambiguous bytecode signature for {}#{}",
                    method.getClassSignature(), method.getMemberName());
                return BytecodeMetrics.none();
            }

            match = candidate;
        }

        return BytecodeMetrics.from(match);
    }

    private static boolean matches(CompiledMethodInfo method, MemberSignatureParts candidate) {
        if (!Objects.equals(method.getClassSignature(), candidate.getFullyQualifiedClassName())
            || !Objects.equals(method.getMemberName(), candidate.getMemberName())) {
            return false;
        }

        String candidateReturn = erasedType(
            candidate.applyGenericSubstitutionsForClassLoading(candidate.getReturnType())
        );

        String storedReturn = erasedType(method.getReturnTypeName());
        if (!Objects.equals(storedReturn, candidateReturn)) {
            return false;
        }

        String[] storedParams = method.getParamTypeNames();
        List<String> candidateParams = candidate.getParamTypes();

        if (storedParams == null || candidateParams == null
            || storedParams.length != candidateParams.size()) {
            return false;
        }

        for (int i = 0; i < storedParams.length; i++) {
            String substituted = candidate.applyGenericSubstitutionsForClassLoading(
                candidateParams.get(i)
            );

            if (!Objects.equals(erasedType(storedParams[i]), erasedType(substituted))) {
                return false;
            }
        }

        return true;
    }

    /**
     * Removes generic decorations while preserving array dimensions.
     * Handles both javap's angle-bracket forms and JITWatch's brace form.
     */
    private static String erasedType(String type) {
        if (type == null) return null;

        StringBuilder result = new StringBuilder(type.length());
        int angleDepth = 0;
        int braceDepth = 0;

        for (int i = 0; i < type.length(); i++) {
            char ch = type.charAt(i);

            if (ch == '<') {
                angleDepth++;
            } else if (ch == '>') {
                if (angleDepth > 0) angleDepth--;
            } else if (ch == '{') {
                braceDepth++;
            } else if (ch == '}') {
                if (braceDepth > 0) braceDepth--;
            } else if (angleDepth == 0 && braceDepth == 0 && !Character.isWhitespace(ch)) {
                result.append(ch);
            }
        }

        String erased = result.toString();
        return erased.endsWith("...")
            ? erased.substring(0, erased.length() - 3) + "[]"
            : erased;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}