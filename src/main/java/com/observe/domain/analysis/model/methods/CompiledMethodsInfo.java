package com.observe.domain.analysis.model.methods;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * The report's compiled-method section: every method that JITWatch recorded a
 * compilation for, plus the aggregate counters derived from those entries while
 * they are collected.
 *
 * <p>The counters are not free data: each one is incremented exactly once by
 * {@link #addMethod(CompiledMethodInfo)} or {@link #addCompilation(CompilationEntry)},
 * so they always agree with {@link #methods}. Mutating the counters or the list
 * from outside would break that agreement — the setters exist only for JSON
 * deserialization.</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompiledMethodsInfo {

    private int compiledMemberCount;
    private int compilationCount;
    private int emittedCount;
    private int failedCount;

    private int c1Count;
    private int c2Count;
    private int c2nCount;
    private int osrCount;
    private int unfinishedCount;

    private long nativeBytesKnown;
    private int unknownNativeSizeCount;

    private final List<CompiledMethodInfo> methods = new ArrayList<>();

    public void addCompilation(CompilationEntry entry) {
        compilationCount++;

        if (entry.isEmitted()) {
            emittedCount++;
        }

        if (entry.isFailed()) {
            failedCount++;
        }

        if (entry.isUnfinished()) {
            unfinishedCount++;
        }

        if (entry.isC2n()) {
            c2nCount++;
        } else if (Compiler.C1.name().toLowerCase().equals(entry.getCompiler())) {
            c1Count++;
        } else if (Compiler.C2.name().toLowerCase().equals(entry.getCompiler())) {
            c2Count++;
        }

        if (entry.isOsr()) {
            osrCount++;
        }

        Integer nativeSize = entry.getNativeSize();

        if (nativeSize == null) {
            unknownNativeSizeCount++;
        } else {
            nativeBytesKnown += nativeSize;
        }
    }

    public void addMethod(CompiledMethodInfo method) {
        methods.add(method);

        if (method.isEmitted()) {
            compiledMemberCount++;
        }
    }
}
