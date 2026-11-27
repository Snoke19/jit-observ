package com.observe.domain.session.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MethodInfoDto {

    private String uuid;
    private String methodName;
    private String signature;
    private String returnTypeName;
    private String[] paramTypeNames;

    private List<CompilationTimelineEntryDto> compilationTimelineEntries;
}
