package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.NumberedLine;
import com.chrisnewland.jitwatch.model.SplitLog;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Data
public final class LifecycleSupplement implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Map<String, LifecycleView> byCompileId = new HashMap<>();
    private int nMethodTags;
    private int makeNotEntrantTags;
    private int deoptimizedTags;
    private int uncommonTrapTags;
    private int trapsWithoutCompileId;
    private int untimedDeopts;

    private LifecycleSupplement() {
    }

    public static LifecycleSupplement of(SplitLog splitLog) {
        LifecycleSupplement supplement = new LifecycleSupplement();
        if (splitLog != null) {
            supplement.scan(splitLog.getCompilationLines());
        }
        return supplement;
    }

    private void scan(List<NumberedLine> lines) {
        if (lines == null) {
            return;
        }
        for (NumberedLine numberedLine : lines) {
            if (numberedLine == null) {
                continue;
            }
            String line = numberedLine.getLine();
            if (line == null) {
                continue;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.charAt(0) != '<') {
                continue;   // tty echo lines such as "142 86 % 3 ... made not entrant"
            }

            if (trimmed.startsWith("<nmethod ")) {
                nMethodTags++;
            } else if (trimmed.startsWith("<make_not_entrant ")) {
                makeNotEntrantTags++;
                String compileId = attribute(trimmed, "compile_id");
                if (compileId != null) {
                    view(compileId).recordInvalidation(secondsAttribute(trimmed), numberedLine.getLineNumber());
                }
            } else if (trimmed.startsWith("<deoptimized ")) {
                deoptimizedTags++;
                String compileId = attribute(trimmed, "compile_id");
                Double stamp = secondsAttribute(trimmed);
                if (stamp == null) {
                    untimedDeopts++;
                }
                if (compileId != null) {
                    view(compileId).recordDeopt(attribute(trimmed, "reason"), stamp);
                }
            } else if (trimmed.startsWith("<uncommon_trap ")) {
                uncommonTrapTags++;
                String compileId = attribute(trimmed, "compile_id");
                if (compileId == null) {
                    // Traps inside a <task> parse tree carry no compile id: counted, never guessed at.
                    trapsWithoutCompileId++;
                } else {
                    view(compileId).recordTrap(attribute(trimmed, "reason"), secondsAttribute(trimmed));
                }
            }
        }
    }

    private LifecycleView view(String compileId) {
        return byCompileId.computeIfAbsent(compileId, key -> LifecycleView.empty());
    }

    public LifecycleView forCompileId(String compileId) {
        LifecycleView view = byCompileId.get(compileId);
        return view == null ? LifecycleView.empty() : view;
    }

    public int getNmethodTags() {
        return nMethodTags;
    }

    public String getSummary() {
        return String.format(Locale.ROOT,
            "nmethod=%d make_not_entrant=%d deoptimized=%d (%d untimed) uncommon_trap=%d (%d without compile_id)",
            nMethodTags, makeNotEntrantTags, deoptimizedTags, untimedDeopts,
            uncommonTrapTags, trapsWithoutCompileId);
    }

    public static String attribute(String line, String name) {
        String needle = name + "='";
        int start = line.indexOf(needle);
        if (start < 0) {
            return null;
        }
        start += needle.length();
        int end = line.indexOf('\'', start);
        if (end < 0) {
            return null;
        }
        return line.substring(start, end);
    }

    public static Double secondsAttribute(String line) {
        String value = attribute(line, "stamp");
        if (value == null) {
            return null;
        }
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }
}
