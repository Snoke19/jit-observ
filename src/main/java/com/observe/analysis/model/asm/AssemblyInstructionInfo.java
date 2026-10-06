package com.observe.analysis.model.asm;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

/**
 * One disassembled instruction. {@code raw} always holds the original
 * {@code AssemblyInstruction.toString()}, so nothing is lost even if an
 * accessor is missing in a future JITWatch.
 */
public class AssemblyInstructionInfo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * Address as a hex string, or null when unknown.
     */
    public String address;
    public String mnemonic;
    public String operands;
    public String comment;
    /**
     * True when the instruction is a safepoint poll.
     */
    public boolean safePoint;
    /**
     * True when the instruction site is an optimised virtual call.
     */
    public boolean optimizedVCall;
    /**
     * Prefixes / suffixes / annotation / extra comment lines, verbatim.
     */
    public final List<String> annotations = new ArrayList<>();
    /**
     * Original {@code toString()} of the JITWatch instruction.
     */
    public String raw;

    @Override
    public String toString() {
        return raw != null ? raw : mnemonic;
    }
}
