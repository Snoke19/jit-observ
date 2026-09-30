package com.observe.model;

import java.util.ArrayList;
import java.util.List;

public class PackageNode {
    public String name;
    /**
     * Fully qualified name of the enclosing package, or null for a root package.
     */
    public String parentName;
    public boolean hasCompiledClasses;
    public final List<PackageNode> children = new ArrayList<>();
    public final List<ClassNode> classes = new ArrayList<>();
}
