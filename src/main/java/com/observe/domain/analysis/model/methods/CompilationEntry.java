package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.session.dto.CompilationKind;
import com.observe.domain.session.dto.CompilationStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompilationEntry {

    private String compileId;
    private String compiler;
    private CompilationKind compilationKind;
    private CompilationStatus status;
    private Integer level;
    private Integer osrBci;

    private String failureReason;

    private Integer nativeSize;
    private Long iicount;

    private Double queuedSeconds;
    private Double startSeconds;
    private Double emitSeconds;

    private boolean emitted;
    private boolean finished;
    private boolean failed;
    private Boolean success;

    public CompilationEntry(Compilation compilation) {
        Tag nMethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Tag task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();
        Tag failure = task != null ? task.getFirstNamedChild("failure") : null;

        this.compileId = compilation.getCompileID();

        this.compiler = TagValues.lower(firstNonNull(
            TagValues.string(nMethod, "compiler"),
            TagValues.string(queued, "compiler")
        ));

        this.compilationKind = CompilationKind.from(firstNonNull(
            TagValues.string(nMethod, "compile_kind"),
            TagValues.string(queued, "compile_kind")
        ));

        this.level = firstNonNull(
            TagValues.integer(nMethod, "level"),
            TagValues.integer(queued, "level")
        );

        this.osrBci = TagValues.integer(queued, "osr_bci");

        this.failureReason = TagValues.string(failure, "reason");

        this.nativeSize = TagValues.integer(taskDone, "nmsize");
        this.iicount = TagValues.longValue(queued, "iicount");

        this.queuedSeconds = TagValues.stampSeconds(queued);
        this.startSeconds = TagValues.stampSeconds(task);
        this.emitSeconds = TagValues.stampSeconds(nMethod);

        this.emitted = nMethod != null;
        this.finished = taskDone != null;
        this.success = TagValues.bool(taskDone, "success");

        this.failed = compilation.isFailed()
            || Boolean.FALSE.equals(success);

        this.status = determineStatus();
    }

    private static <T> T firstNonNull(T first, T second) {
        return first != null ? first : second;
    }

    private CompilationStatus determineStatus() {
        if (failed) {
            return CompilationStatus.FAILED;
        }

        if (emitted) {
            return CompilationStatus.EMITTED;
        }

        if (finished) {
            return CompilationStatus.UNKNOWN;
        }

        if (startSeconds != null) {
            return CompilationStatus.COMPILING;
        }

        if (queuedSeconds != null) {
            return CompilationStatus.QUEUED;
        }

        return CompilationStatus.UNKNOWN;
    }

    public boolean isOsr() {
        return compilationKind == CompilationKind.OSR;
    }

    public boolean isC2n() {
        return compilationKind == CompilationKind.C2N;
    }

    public boolean isUnfinished() {
        return !finished;
    }
}
