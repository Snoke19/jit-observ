package com.observe.model.asm;

import java.util.ArrayList;
import java.util.List;

public class AssemblyInfo {
    public String architecture;
    public String signature;
    public String header;
    public String nativeAddress;
    public String entryAddress;
    public int maxAnnotationWidth;
    public final List<AssemblyBlockInfo> blocks = new ArrayList<>();
}
