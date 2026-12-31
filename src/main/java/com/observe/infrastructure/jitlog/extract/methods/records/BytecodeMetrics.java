package com.observe.infrastructure.jitlog.extract.methods.records;

import com.chrisnewland.jitwatch.model.bytecode.ExceptionTable;
import com.chrisnewland.jitwatch.model.bytecode.LineTable;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;

import java.util.List;

public record BytecodeMetrics(Integer sizeBytes,
                              Integer instructionCount,
                              Integer exceptionHandlerCount,
                              Integer lineTableEntryCount,
                              Integer firstSourceLine,
                              Integer lastSourceLine) {

    private static final BytecodeMetrics NONE =
        new BytecodeMetrics(null, null, null, null, null, null);

    public static BytecodeMetrics none() {
        return NONE;
    }

    public static BytecodeMetrics from(MemberBytecode bytecode) {
        if (bytecode == null) return NONE;

        LineTable lineTable = bytecode.getLineTable();
        int[] sourceRange = lineTable == null ? null : lineTable.getSourceRange();
        boolean validRange = hasSourceRange(sourceRange);
        Integer lineTableEntryCount = lineTable == null ? null : lineTable.size();

        return new BytecodeMetrics(
            bytecode.size(),
            sizeOfList(bytecode.getInstructions()),
            sizeOfTable(bytecode.getExceptionTable()),
            lineTableEntryCount,
            validRange ? sourceRange[0] : null,
            validRange ? sourceRange[1] : null
        );
    }

    private static Integer sizeOfList(List<?> list) {
        return list == null ? null : list.size();
    }

    private static Integer sizeOfTable(ExceptionTable table) {
        return table == null ? null : table.size();
    }

    private static boolean hasSourceRange(int[] range) {
        return range != null && range.length >= 2 && range[0] > 0 && range[1] > 0;
    }
}