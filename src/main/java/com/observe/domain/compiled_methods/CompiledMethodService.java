package com.observe.domain.compiled_methods;

import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.dto.methods.MethodInfoDto;
import com.observe.domain.session.dto.methods.MethodOptionDto;
import com.observe.domain.session.dto.methods.MethodsGeneralDto;
import com.observe.domain.session.mapper.MethodInfoMapper;
import com.observe.domain.session.mapper.MethodsGeneralMapper;
import com.observe.exception.MethodNotFoundException;
import com.observe.shared.pagination.PageRequest;
import com.observe.shared.pagination.PagedResponse;
import lombok.RequiredArgsConstructor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

@RequiredArgsConstructor
public class CompiledMethodService {

    private final CompiledMethodRepository compiledMethodRepository;

    private static String packageNameOf(String classSignature) {
        int lastDot = classSignature.lastIndexOf('.');
        return lastDot > 0 ? classSignature.substring(0, lastDot) : null;
    }

    public MethodInfoDto getMethodById(String workspaceId, String sessionId, UUID methodId) {
        return compiledMethodRepository.findById(UUID.fromString(sessionId), methodId)
            .map(MethodInfoMapper.INSTANCE::toDto)
            .orElseThrow(() -> new MethodNotFoundException(methodId.toString()));
    }

    private static void incrementPackageAndAncestors(Map<String, Integer> counts, String packageName) {
        int dot = packageName.indexOf('.');
        while (dot != -1) {
            counts.merge(packageName.substring(0, dot), 1, Integer::sum);
            dot = packageName.indexOf('.', dot + 1);
        }
        counts.merge(packageName, 1, Integer::sum);
    }

    private static List<String> parseCommaSeparatedTokens(String input) {
        if (input == null || input.isBlank()) return List.of();


        return Stream.of(input.split(","))
            .map(String::trim)
            .filter(token -> !token.isEmpty())
            .toList();
    }

    public PagedResponse<MethodsGeneralDto> findReportMethods(String workspaceId,
                                                              String sessionId,
                                                              String packageFilter,
                                                              String search,
                                                              PageRequest page) {

        List<String> packageTokens = parseCommaSeparatedTokens(packageFilter);

        List<CompiledMethodInfo> matched = compiledMethodRepository.findMethods(sessionId, packageTokens, search, page);
        long total = compiledMethodRepository.countMethods(sessionId, packageTokens, search);

        MethodsGeneralDto methods = MethodsGeneralMapper.INSTANCE.toDto(CompiledMethodsInfo.of(matched));
        return PagedResponse.of(methods, total, page);
    }

    public List<MethodOptionDto> findMethodOptions(String workspaceId, String sessionId) {
        List<CompiledMethodInfo> compiledMethodsInfo = compiledMethodRepository.findById(UUID.fromString(sessionId));

        return compiledMethodsInfo.stream()
            .map(method -> MethodOptionDto.builder()
                .methodId(method.getMethodId().toString())
                .methodName(method.getMemberName())
                .signature(method.getClassSignature())
                .returnTypeName(method.getReturnTypeName())
                .paramTypeNames(method.getParamTypeNames())
                .build())
            .toList();
    }

    public Map<String, Integer> findMethodPackages(String workspaceId, String sessionId) {
        List<CompiledMethodInfo> compiledMethodsInfo = compiledMethodRepository.findById(UUID.fromString(sessionId));

        Map<String, Integer> counts = new HashMap<>();

        for (CompiledMethodInfo method : compiledMethodsInfo) {
            if (method.getClassSignature() == null) {
                continue;
            }

            String methodPackage = packageNameOf(method.getClassSignature());
            if (methodPackage != null) {
                incrementPackageAndAncestors(counts, methodPackage);
            }
        }

        return counts;
    }
}