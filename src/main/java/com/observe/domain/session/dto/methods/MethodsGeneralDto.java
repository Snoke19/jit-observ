package com.observe.domain.session.dto.methods;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
public class MethodsGeneralDto {

    @Builder.Default
    private final List<MethodDto> methods = new ArrayList<>();
}
