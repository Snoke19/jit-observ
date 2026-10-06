package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Snapshot of one XML tag from a {@code <task>} tree. Nothing is discarded.
 */
public class RawTag implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public final String name;
    public final Map<String, String> attributes = new LinkedHashMap<>();
    public String text;
    public final List<RawTag> children = new ArrayList<>();

    public RawTag(String name) {
        this.name = name;
    }

    /**
     * Number of tags in this sub-tree, including this one.
     */
    public int size() {
        int n = 1;
        for (RawTag c : children) {
            n += c.size();
        }
        return n;
    }
}
