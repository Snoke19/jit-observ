package com.observe.model;

import java.util.ArrayList;
import java.util.List;

public class BytecodeInfo {
    public int offset;
    public String mnemonic;
    public String comment;
    public final List<String> parameters = new ArrayList<>();
}
