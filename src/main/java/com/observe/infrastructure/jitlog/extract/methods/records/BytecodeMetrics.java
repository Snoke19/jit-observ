package com.observe.infrastructure.jitlog.extract.methods.records;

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

        LineTable lineTable = bytecode.getLineTable();
        int[] sourceRange = lineTable == null ? null : lineTable.getSourceRange();

        return new BytecodeMetrics(
            bytecode.size(),
            instructionCount,
            exceptionHandlerCount,
            lineTable == null ? null : lineTable.size(),
            hasSourceRange(sourceRange) ? sourceRange[0] : null,
            hasSourceRange(sourceRange) ? sourceRange[1] : null
        );
    }

    private static boolean hasSourceRange(int[] range) {
        return range != null && range.length >= 2 && range[0] > 0 && range[1] > 0;
    }
}