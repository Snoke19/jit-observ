package com.observe.domain.session.dto.methods;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
public class AbstractMethodDto {

    private String methodId;
    private String methodName;
    private String signature;
    private String returnTypeName;
    private String[] paramTypeNames;
}
