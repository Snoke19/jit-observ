package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.bytecode.LineTable;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;

public record BytecodeMetrics(Integer sizeBytes,
                              Integer instructionCount,
                              Integer exceptionHandlerCount,
                              Integer lineTableEntryCount,
                              Integer firstSourceLine,
                              Integer lastSourceLine) {

    private static final BytecodeMetrics NONE = new BytecodeMetrics(
        null, null, null, null, null, null
    );

    public static BytecodeMetrics none() {
        return NONE;
    }

    public static BytecodeMetrics from(MemberBytecode bytecode) {
        if (bytecode == null) return NONE;

        Integer instructionCount = bytecode.getInstructions() == null ? null : bytecode.getInstructions().size();
        Integer exceptionHandlerCount = bytecode.getExceptionTable() == null ? null : bytecode.getExceptionTable().size();

        Integer lineTableEntryCount = null;
        Integer firstSourceLine = null;
        Integer lastSourceLine = null;

        LineTable lineTable = bytecode.getLineTable();
        if (lineTable != null) {
            lineTableEntryCount = lineTable.size();

            int[] sourceRange = lineTable.getSourceRange();
            if (sourceRange != null
                && sourceRange.length >= 2
                && sourceRange[0] > 0
                && sourceRange[1] > 0) {
                firstSourceLine = sourceRange[0];
                lastSourceLine = sourceRange[1];
            }
        }

        return new BytecodeMetrics(
            bytecode.size(),
            instructionCount,
            exceptionHandlerCount,
            lineTableEntryCount,
            firstSourceLine,
            lastSourceLine
        );
    }
}