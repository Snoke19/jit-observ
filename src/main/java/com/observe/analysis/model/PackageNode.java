package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

public class PackageNode implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String name;
    /**
     * Fully qualified name of the enclosing package, or null for a root package.
     */
    public String parentName;
    public boolean hasCompiledClasses;
    public final List<PackageNode> children = new ArrayList<>();
    public final List<ClassNode> classes = new ArrayList<>();
}
