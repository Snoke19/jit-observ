package com.observe.domain.session;

import com.observe.domain.analysis.model.methods.CompiledMethodInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import com.observe.domain.session.model.Session;
import com.observe.exception.ReportFileNotFoundException;
import com.observe.exception.SessionNotFoundException;
import lombok.RequiredArgsConstructor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@RequiredArgsConstructor
public class MethodFilter {

    private final SessionService sessionService;

    public static boolean matchesAnyPackageFilter(String classSignature, List<String> tokens) {
        if (classSignature == null) {
            return false;
        }
        return tokens.stream().anyMatch(token -> classSignature.startsWith(token + "."));
    }

    public static boolean matchesSearchFilter(CompiledMethodInfo method, String word) {
        String needle = word == null ? "" : word.trim().toLowerCase();
        if (needle.isEmpty()) {
            return true;
        }

        String haystack = Stream.of(
                method.getMemberName(),
                method.getClassSignature(),
                method.getLastNmethodCompiler(),
                method.getLastCompilationKind(),
                method.getLastLevel())
            .filter(Objects::nonNull)
            .map(Object::toString)
            .map(String::toLowerCase)
            .collect(Collectors.joining(" "));

        return haystack.contains(needle);
    }

    public Map<String, Integer> getMethodPackages(String workspaceId, String sessionId) {

        Session session = sessionService.find(sessionId, workspaceId).orElseThrow(() -> new SessionNotFoundException(sessionId));

        CompiledMethodsInfo compiledMethodsInfo = sessionService.findAnalysisReport(session, sessionId).getCompiledMethodsInfo();
        if (compiledMethodsInfo == null) {
            throw new ReportFileNotFoundException(sessionId);
        }

        Map<String, Integer> counts = new HashMap<>();

        for (CompiledMethodInfo method : compiledMethodsInfo.getMethods()) {

            if (method.getClassSignature() == null) {
                continue;
            }

            String methodPackage = packageNameOf(method.getClassSignature());
            if (methodPackage == null) {
                continue;
            }

            int dot = methodPackage.indexOf('.');

            while (dot != -1) {
                String prefix = methodPackage.substring(0, dot);
                counts.merge(prefix, 1, Integer::sum);

                dot = methodPackage.indexOf('.', dot + 1);
            }

            counts.merge(methodPackage, 1, Integer::sum);
        }

        return counts;
    }

    private String packageNameOf(String classSignature) {
        int lastDot = classSignature.lastIndexOf('.');
        return lastDot > 0 ? classSignature.substring(0, lastDot) : null;
    }
}
