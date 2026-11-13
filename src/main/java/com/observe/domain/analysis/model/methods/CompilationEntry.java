package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

@Data
public class CompilationEntry implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String compileId;

    private final String compiler;
    private final String compileKind;
    private Integer level;
    private final Integer osrBci;

    private final Integer nativeSize;
    private final Integer codeSize;
    private Integer bytecodeSize;

    private final Double queuedSeconds;
    private final Double startSeconds;
    private final Double emitSeconds;
    private final Double durationSeconds;

    private final boolean emitted;
    private final boolean finished;
    private final Boolean success;

    private final Long hotCount;
    private final Long count;
    private final Long backedgeCount;
    private final Long iicount;

    private final String compilerThread;
    private final InlineSummary inline;
    private LifecycleView lifecycle = LifecycleView.empty();

    public CompilationEntry(Compilation compilation) {
        this.compileId = compilation.getCompileID();

        Tag nMethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Tag task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();

        String rawCompiler = TagValues.string(nMethod, "compiler");
        if (rawCompiler == null) {
            rawCompiler = TagValues.string(queued, "compiler");
        }
        this.compiler = TagValues.lower(rawCompiler);
        String rawKind = TagValues.string(nMethod, "compile_kind");
        if (rawKind == null) {
            rawKind = TagValues.string(queued, "compile_kind");
        }
        this.compileKind = rawKind == null ? "normal" : TagValues.lower(rawKind);
        this.level = TagValues.integer(nMethod, "level");
        if (this.level == null) {
            this.level = TagValues.integer(queued, "level");
        }
        this.osrBci = TagValues.integer(queued, "osr_bci");
        this.nativeSize = TagValues.integer(taskDone, "nmsize");
        this.codeSize = TagValues.integer(nMethod, "size");
        this.bytecodeSize = TagValues.integer(task, "bytes");
        if (this.bytecodeSize == null) {
            this.bytecodeSize = TagValues.integer(queued, "bytes");
        }
        this.queuedSeconds = TagValues.stampSeconds(queued);
        this.startSeconds = TagValues.stampSeconds(task);
        this.emitSeconds = TagValues.stampSeconds(nMethod);
        this.durationSeconds = (startSeconds != null && emitSeconds != null) ? emitSeconds - startSeconds : null;
        this.emitted = nMethod != null;
        this.finished = taskDone != null;
        this.success = TagValues.bool(taskDone, "success");
        this.hotCount = TagValues.longValue(queued, "hot_count");
        this.count = TagValues.longValue(queued, "count");
        this.backedgeCount = TagValues.longValue(queued, "backedge_count");
        this.iicount = TagValues.longValue(queued, "iicount");
        this.compilerThread = compilation.getCompilerThread() == null ? null : compilation.getCompilerThread().getThreadName();
        this.inline = InlineSummary.of(task);
    }

    public void attachLifecycle(LifecycleView view) {
        if (view != null) {
            this.lifecycle = view;
        }
    }

    public boolean isOsr() {
        return "osr".equals(compileKind);
    }

    public boolean isC2n() {
        return "c2n".equals(compileKind);
    }

    public boolean isFailed() {
        return Boolean.FALSE.equals(success);
    }

    public boolean isUnfinished() {
        return !finished && !emitted;
    }
}
