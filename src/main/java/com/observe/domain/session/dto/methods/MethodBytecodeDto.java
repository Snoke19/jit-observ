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

    @Builder.Default
    private List<CompilationTimelineEntryDto> compilationTimelineEntries = List.of();
}
