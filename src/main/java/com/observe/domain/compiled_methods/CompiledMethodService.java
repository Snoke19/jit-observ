package com.observe.domain.compiled_methods;

import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.dto.methods.MethodsGeneralDto;
import com.observe.domain.session.mapper.MethodsGeneralMapper;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.exception.ReportFileNotFoundException;
import com.observe.exception.SessionNotFoundException;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

@RequiredArgsConstructor
public class CompiledMethodService {

    private final CompiledMethodRepository compiledMethodRepository;
    private final SessionRepository sessionRepository;

    public MethodsGeneralDto findReportMethods(String workspaceId, String sessionId, String packageFilter, String search) {
        Session session = sessionRepository.findByIdAndWorkspaceId(
                sessionId.toLowerCase(Locale.ROOT),
                workspaceId.toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new SessionNotFoundException(sessionId));
        if (!session.isDone()) {
            throw new ReportFileNotFoundException(sessionId);
        }

        List<String> packageTokens = packageFilter == null || packageFilter.isBlank()
            ? List.of()
            : Stream.of(packageFilter.split(",")).map(String::trim).filter(token -> !token.isEmpty()).toList();

        List<CompiledMethodInfo> matched = compiledMethodRepository.findBySessionId(UUID.fromString(sessionId), packageTokens, search);

        CompiledMethodsInfo scoped = CompiledMethodsInfo.of(matched);
        return MethodsGeneralMapper.INSTANCE.toDto(scoped);
    }
}
