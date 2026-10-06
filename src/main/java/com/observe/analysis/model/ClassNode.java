package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

public class ClassNode implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String name;
    public String fullyQualifiedName;
    public boolean isInterface;
    public boolean isMissingDef;
    public boolean hasCompiledMethods;
    public String packageName;
    public final List<String> treePath = new ArrayList<>();
    public final List<MethodProfile> members = new ArrayList<>();
}
