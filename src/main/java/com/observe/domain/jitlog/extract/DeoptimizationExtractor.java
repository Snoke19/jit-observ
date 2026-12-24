package com.observe.domain.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.analysis.report.deoptimization.DeoptimizationInfo;
import com.observe.domain.analysis.report.methods.TagValues;
import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;

import java.util.*;

/**
 * Maps captured top-level runtime deoptimization tags to immutable report
 * events. Correlation is limited to compile IDs present in compiled methods;
 * missing values stay null and original attributes are preserved.
 */
public final class DeoptimizationExtractor {

    private DeoptimizationExtractor() {
    }

    public static List<DeoptimizationInfo> extract(List<Tag> tags, CompiledMethodsInfo compiledMethods) {
        return extract(tags, compiledMethods, Map.of());
    }

    public static List<DeoptimizationInfo> extract(List<Tag> tags,
                                                   CompiledMethodsInfo compiledMethods,
                                                   Map<String, String> compileIdMethods) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }

        Map<String, String> methodByCompileId = methodByCompileId(compiledMethods);
        Map<String, String> capturedMethods = compileIdMethods == null ? Map.of() : compileIdMethods;
        List<OrderedEvent> pending = new ArrayList<>(tags.size());

        for (int i = 0; i < tags.size(); i++) {
            Tag tag = tags.get(i);
            if (tag == null) continue;

            DeoptimizationInfo.Type type = typeOf(tag.getName());
            if (type == null) continue;

            pending.add(new OrderedEvent(i, toInfo(tag, type, capturedMethods, methodByCompileId)));
        }

        pending.sort(Comparator
            .comparing((OrderedEvent event) -> event.info().timestampMillis(),
                Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparingInt(OrderedEvent::originalIndex));

        return pending.stream().map(OrderedEvent::info).toList();
    }

    private static DeoptimizationInfo toInfo(Tag tag,
                                             DeoptimizationInfo.Type type,
                                             Map<String, String> capturedMethods,
                                             Map<String, String> methodByCompileId) {
        String compileId = TagValues.string(tag, "compile_id");
        Tag jvms = type == DeoptimizationInfo.Type.UNCOMMON_TRAP ? jvms(tag) : null;
        String method = TagValues.string(jvms, "method");
        if (method == null && compileId != null) {
            method = capturedMethods.get(compileId);
        }
        if (method == null && compileId != null) {
            method = methodByCompileId.get(compileId);
        }
        Integer bci = TagValues.intValue(jvms, "bci");
        if (bci == null && jvms == null) {
            bci = TagValues.intValue(tag, "bci");
        }

        Map<String, String> attributes = tag.getAttributes() == null
            ? Map.of()
            : new LinkedHashMap<>(tag.getAttributes());

        return new DeoptimizationInfo(
            type,
            TagValues.stampMillis(tag),
            compileId,
            Compiler.classify(TagValues.string(tag, "compiler")),
            CompilationKind.from(TagValues.string(tag, "compile_kind")),
            method,
            bci,
            TagValues.string(tag, "reason"),
            TagValues.string(tag, "action"),
            TagValues.string(tag, "debug_id"),
            attributes
        );
    }

    private static Tag jvms(Tag tag) {
        if (tag.getChildren() == null) return null;

        for (Tag child : tag.getChildren()) {
            if (child != null && "jvms".equals(child.getName())) {
                return child;
            }
        }
        return null;
    }

    private static DeoptimizationInfo.Type typeOf(String tagName) {
        if (tagName == null) return null;

        return switch (tagName) {
            case "uncommon_trap" -> DeoptimizationInfo.Type.UNCOMMON_TRAP;
            case "make_not_entrant" -> DeoptimizationInfo.Type.MAKE_NOT_ENTRANT;
            case "dependency_failed" -> DeoptimizationInfo.Type.DEPENDENCY_FAILED;
            default -> null;
        };
    }

    private static Map<String, String> methodByCompileId(CompiledMethodsInfo compiledMethods) {
        Map<String, String> methods = new HashMap<>();
        if (compiledMethods == null) return methods;

        for (CompiledMethodInfo method : compiledMethods.getMethods()) {
            if (method == null) continue;

            String display = methodDisplay(method);
            for (CompilationEntry entry : method.getCompilationEntries()) {
                if (entry != null && entry.getCompileId() != null) {
                    methods.putIfAbsent(entry.getCompileId(), display);
                }
            }
        }
        return methods;
    }

    private static String methodDisplay(CompiledMethodInfo method) {
        String parameters = method.getParamTypeNames() == null
            ? ""
            : String.join(",", method.getParamTypeNames());
        String owner = method.getClassSignature() == null ? "" : method.getClassSignature() + " ";
        return owner + method.getMemberName() + "(" + parameters + ")";
    }

    private record OrderedEvent(int originalIndex, DeoptimizationInfo info) {
    }
}
