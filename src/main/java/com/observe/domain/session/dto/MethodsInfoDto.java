package com.observe.domain.session.dto;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
public class MethodsInfoDto {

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
    private int packageFilteredMemberCount;

    @Builder.Default
    private final List<MethodDto> methods = new ArrayList<>();
}
