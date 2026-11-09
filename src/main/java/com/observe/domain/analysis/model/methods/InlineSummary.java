package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

@Data
public class InlineSummary implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private int inlined;
    private int failed;
    private int calls;
    private int maxParseDepth;
    private String firstFailureReason;

    public static InlineSummary of(Tag task) {
        InlineSummary summary = new InlineSummary();
        if (task != null) {
            summary.walk(task, 0);
        }
        return summary;
    }

    private void walk(Tag tag, int depth) {
        if (tag == null) {
            return;
        }
        String name = tag.getName();
        if (name == null) {
            return;
        }

        switch (name) {
            case "inline_success":
                inlined++;
                return;
            case "inline_fail": {
                failed++;
                if (firstFailureReason == null) {
                    firstFailureReason = tag.getAttributes().get("reason");
                }
                return;
            }
            case "call":
                calls++;
                return;
            case "parse":
                if (depth > maxParseDepth) {
                    maxParseDepth = depth;
                }
                break;
            default:
                break;
        }

        List<Tag> children = tag.getChildren();
        if (children != null) {
            for (Tag child : children) {
                walk(child, depth + 1);
            }
        }
    }

    public int getDecisions() {
        return inlined + failed;
    }

    public boolean isEmpty() {
        return inlined == 0 && failed == 0 && calls == 0;
    }

    public String getDisplay() {
        return inlined + "/" + getDecisions();
    }
}