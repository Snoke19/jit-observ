package com.observe.analysis.model.asm;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

public class AssemblyBlockInfo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public String title;
    public final List<AssemblyInstructionInfo> instructions = new ArrayList<>();
}
