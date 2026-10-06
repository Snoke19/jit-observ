package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

public class BytecodeInfo implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public int offset;
    public String mnemonic;
    public String comment;
    public final List<String> parameters = new ArrayList<>();
}
