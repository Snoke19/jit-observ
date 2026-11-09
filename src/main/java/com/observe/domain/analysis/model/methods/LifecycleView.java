package com.observe.domain.analysis.model.methods;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class LifecycleView implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private int invalidationCount;
    private Double invalidatedSeconds;

    private final List<String> deoptReasons = new ArrayList<>();
    private final List<String> trapReasons = new ArrayList<>();
    private Double lastTrapSeconds;
    private int untimedDeoptCount;

    private Long invalidatedAtLine;

    public static LifecycleView empty() {
        return new LifecycleView();
    }

    public void recordInvalidation(Double seconds, Long lineNumber) {
        invalidationCount++;
        if (invalidatedSeconds == null && seconds != null) {
            invalidatedSeconds = seconds;
            invalidatedAtLine = lineNumber;
        }
    }

    public void recordDeopt(String reason, Double seconds) {
        deoptReasons.add(reason == null ? "unknown reason" : reason);
        if (seconds == null) {
            untimedDeoptCount++;
        }
    }

    public void recordTrap(String reason, Double seconds) {
        trapReasons.add(reason == null ? "unknown reason" : reason);
        if (seconds != null) {
            lastTrapSeconds = seconds;
        }
    }

    public boolean isEmpty() {
        return invalidationCount == 0 && deoptReasons.isEmpty() && trapReasons.isEmpty();
    }
}