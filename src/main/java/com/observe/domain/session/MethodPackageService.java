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

@RequiredArgsConstructor
public class MethodPackageService {

    private final SessionService sessionService;

    /**
     * Whether a method's fully qualified class name falls under at least one
     * of the selected package tokens (OR semantics). Matching is
     * boundary-aware: {@code com.observe} matches {@code com.observe.demo.Alpha}
     * but not {@code com.observer.Alpha} or {@code org.observe.Alpha}.
     * Methods without a class (hidden classes, generated lambdas) never match.
     */
    public static boolean matchesAnyPackageFilter(String classSignature, List<String> tokens) {
        if (classSignature == null) {
            return false;
        }
        return tokens.stream().anyMatch(token -> classSignature.startsWith(token + "."));
    }

    public Map<String, Integer> getMethodPackages(String workspaceId, String sessionId) {

        Session session = sessionService.find(sessionId, workspaceId).orElseThrow(() -> new SessionNotFoundException(sessionId));

        // A report written before the compiled-methods section existed leaves it null.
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
