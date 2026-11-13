package com.observe.domain.analysis.model.methods;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class CompiledMethodsInfo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private int modelClassCount;
    private int rootPackageCount;
    private int memberCount;
    private int compiledMemberCount;
    private int compilationCount;
    private int emittedCount;
    private int unfinishedCount;
    private int failedCount;

    private int c1Count;
    private int c2Count;
    private int c2nCount;
    private int osrCount;

    private int nativeBytesKnown;
    private int unknownNativeSizeCount;

    private int nmethodTagsInLog;
    private int droppedCompilations;

    private int codeCacheCompilationEvents;

    private String lifecycleSummary;

    private final List<CompiledMethodInfo> methods = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();

    public void countCompiler(CompilationEntry entry) {
        if (entry.isC2n()) {
            c2nCount++;
        } else if ("c1".equals(entry.getCompiler())) {
            c1Count++;
        } else if ("c2".equals(entry.getCompiler())) {
            c2Count++;
        }
        if (entry.isOsr()) {
            osrCount++;
        }
    }

    public void addNativeBytes(Integer size) {
        if (size == null) {
            unknownNativeSizeCount++;
        } else {
            nativeBytesKnown += size;
        }
    }

    public void addMethod(CompiledMethodInfo method) {
        methods.add(method);
    }

    public void warn(String warning) {
        warnings.add(warning);
    }

    public String getSummary() {
        return "classes=" + modelClassCount
            + " members=" + memberCount
            + " compiledMembers=" + compiledMemberCount
            + " compilations=" + compilationCount
            + " emitted=" + emittedCount
            + " unfinished=" + unfinishedCount
            + " failed=" + failedCount
            + " c1=" + c1Count + " c2=" + c2Count + " c2n=" + c2nCount + " osr=" + osrCount
            + " nativeBytes=" + nativeBytesKnown
            + " nativeSizeUnknown=" + unknownNativeSizeCount
            + " nmethodTags=" + nmethodTagsInLog
            + " dropped=" + droppedCompilations;
    }
}