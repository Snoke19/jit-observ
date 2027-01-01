package com.observe.domain.compiled_methods;

import com.observe.domain.compiled_methods.mapper.MethodInfoMapper;
import com.observe.domain.compiled_methods.mapper.MethodsGeneralMapper;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.dto.methods.CompiledMethodsDto;
import com.observe.domain.session.dto.methods.CompiledMethodsStatisticsDto;
import com.observe.domain.session.dto.methods.MethodBytecodeDto;
import com.observe.domain.session.dto.methods.MethodSelectorDto;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.exception.MethodNotFoundException;
import com.observe.exception.SessionNotFoundException;
import com.observe.infrastructure.jitlog.extract.methods.MethodBytecodeResolver;
import com.observe.infrastructure.jitlog.extract.methods.records.BytecodeMetrics;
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
    private final SessionRepository sessionRepository;

    public MethodBytecodeDto getMethodById(String workspaceId, String sessionId, UUID methodId) {
        requireSession(workspaceId, sessionId);
        return compiledMethodRepository.findById(UUID.fromString(sessionId), methodId)
            .map(MethodInfoMapper.INSTANCE::toDto)
            .orElseThrow(() -> new MethodNotFoundException(methodId.toString()));
    }

    private static List<String> parseCommaSeparatedTokens(String input) {
        if (input == null || input.isBlank()) return List.of();

        return Stream.of(input.split(","))
            .map(String::trim)
            .filter(token -> !token.isEmpty())
            .toList();
    }

    public PagedResponse<CompiledMethodsDto> findReportMethods(String workspaceId,
                                                               String sessionId,
                                                               String packageFilter,
                                                               String search,
                                                               PageRequest page) {
        requireSession(workspaceId, sessionId);
        List<String> packageTokens = parseCommaSeparatedTokens(packageFilter);

        List<CompiledMethodInfo> matched = compiledMethodRepository.findMethods(sessionId, packageTokens, search, page);
        long total = compiledMethodRepository.countMethods(sessionId, packageTokens, search);

        CompiledMethodsDto methods = MethodsGeneralMapper.INSTANCE.toDto(CompiledMethodsInfo.of(matched));
        return PagedResponse.of(methods, total, page);
    }

    public CompiledMethodsStatisticsDto findMethodsStatistics(String workspaceId, String sessionId) {
        requireSession(workspaceId, sessionId);
        List<CompiledMethodInfo> methods = compiledMethodRepository.findById(UUID.fromString(sessionId));
        return MethodsGeneralMapper.INSTANCE.toStatisticsDto(CompiledMethodsInfo.of(methods));
    }

    public PagedResponse<List<MethodSelectorDto>> findMethodOptions(String workspaceId,
                                                                    String sessionId,
                                                                    String search,
                                                                    PageRequest page) {
        requireSession(workspaceId, sessionId);

        List<MethodSelectorDto> options = compiledMethodRepository.findMethodOptions(sessionId, search, page).stream()
            .map(this::mapMethodOption)
            .toList();

        long total = compiledMethodRepository.countMethodOptions(sessionId, search);
        return PagedResponse.of(options, total, page);
    }

    private static String packageNameOf(String classSignature) {
        int lastDot = classSignature.lastIndexOf('.');
        return lastDot > 0 ? classSignature.substring(0, lastDot) : null;
    }

    private static void incrementPackageAndAncestors(Map<String, Integer> counts, String packageName) {
        int dot = packageName.indexOf('.');
        while (dot != -1) {
            counts.merge(packageName.substring(0, dot), 1, Integer::sum);
            dot = packageName.indexOf('.', dot + 1);
        }
        counts.merge(packageName, 1, Integer::sum);
    }

    public BytecodeMetrics getBytecodeMetrics(String workspaceId, String sessionId, UUID methodId) {
        Session optionalSession = sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        CompiledMethodInfo methodBytecodeDto = compiledMethodRepository.findById(UUID.fromString(sessionId), methodId)
            .orElseThrow(() -> new MethodNotFoundException(methodId.toString()));

        return MethodBytecodeResolver.resolve(methodBytecodeDto, optionalSession.getClassLocations());
    }

    public Map<String, Integer> findMethodPackages(String workspaceId, String sessionId) {
        requireSession(workspaceId, sessionId);
        List<String> classSignatures = compiledMethodRepository.findClassSignatures(UUID.fromString(sessionId));

        Map<String, Integer> counts = new HashMap<>();

        for (String signature : classSignatures) {
            String methodPackage = packageNameOf(signature);
            if (methodPackage != null) {
                incrementPackageAndAncestors(counts, methodPackage);
            }
        }

        return counts;
    }

    private void requireSession(String workspaceId, String sessionId) {
        if (sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId).isEmpty()) {
            throw new SessionNotFoundException(sessionId);
        }
    }

    private MethodSelectorDto mapMethodOption(CompiledMethodInfo info) {
        return MethodSelectorDto.builder()
            .methodId(info.getMethodId().toString())
            .methodName(info.getMemberName())
            .signature(info.getClassSignature())
            .returnTypeName(info.getReturnTypeName())
            .paramTypeNames(info.getParamTypeNames())
            .build();
    }
}