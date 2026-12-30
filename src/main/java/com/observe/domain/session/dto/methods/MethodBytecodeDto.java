package com.observe.domain.session.dto.methods;

import lombok.*;

import java.util.List;

@Data
@SuperBuilder
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class MethodBytecodeDto extends AbstractMethodDto {

    private String modifiers;
    private boolean constructor;

    private Integer bytecodeSizeBytes;
    private Integer bytecodeInstructionCount;
    private Integer exceptionHandlerCount;
    private Integer lineTableEntryCount;
    private Integer firstSourceLine;
    private Integer lastSourceLine;

    @Builder.Default
    private List<CompilationTimelineEntryDto> compilationTimelineEntries = List.of();
}
