package com.observe.analysis.model.asm;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

public class AssemblyInfo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public String architecture;
    public String signature;
    public String header;
    public String nativeAddress;
    public String entryAddress;
    public int maxAnnotationWidth;
    public final List<AssemblyBlockInfo> blocks = new ArrayList<>();
}
