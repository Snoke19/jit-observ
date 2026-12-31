package com.observe.domain.session.dto.methods;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MethodSelectorDto {

    private String methodId;
    private String methodName;
    private String signature;
    private String returnTypeName;
    private String[] paramTypeNames;
}
