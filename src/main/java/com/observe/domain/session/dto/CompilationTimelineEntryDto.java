package com.observe.domain.session.dto;

import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationTimelineEntryDto {

    private String compileId;
    private String failureReason;
    private boolean failed;
    private boolean stale;
    private boolean emitted;

    private Compiler compiler;
    private CompilationKind compilationKind;
    private Level level;

    private Double queuedSeconds;
    private Double compileStartSeconds;
    private Double methodEmitSeconds;

    private Long iicount;
    private Long nativeSize;

    private Integer osrBci;
    private Long bytes;
    private Long count;
    private Long backEdgeCount;
    private Boolean blocking;
}
