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

    public Map<String, Integer> findMethodPackages(String workspaceId, String sessionId) {
        List<CompiledMethodInfo> compiledMethodsInfo = compiledMethodRepository.findById(UUID.fromString(sessionId));

        Map<String, Integer> counts = new HashMap<>();

        for (CompiledMethodInfo method : compiledMethodsInfo) {
            if (method.getClassSignature() == null) {
                continue;
            }

            String methodPackage = packageNameOf(method.getClassSignature());
            if (methodPackage == null) {
                continue;
            }

            int dot = methodPackage.indexOf('.');

            while (dot != -1) {
                counts.merge(methodPackage.substring(0, dot), 1, Integer::sum);
                dot = methodPackage.indexOf('.', dot + 1);
            }

            counts.merge(methodPackage, 1, Integer::sum);
        }

        return counts;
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

    public MethodsGeneralDto findReportMethods(String workspaceId,
                                               String sessionId,
                                               String packageFilter,
                                               String search,
                                               int limit,
                                               int offset) {
        List<String> packageTokens = packageFilter == null || packageFilter.isBlank()
            ? List.of()
            : Stream.of(packageFilter.split(",")).map(String::trim).filter(token -> !token.isEmpty()).toList();

        List<CompiledMethodInfo> matched = compiledMethodRepository.findMethods(sessionId, packageTokens, search, limit, offset);
        return MethodsGeneralMapper.INSTANCE.toDto(CompiledMethodsInfo.of(matched));
    }
}