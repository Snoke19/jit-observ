package com.observe.domain.session.dto.methods;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Identity fields of one compiled method, for selectors that need to list and
 * identify methods without loading the full compiled-methods report.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MethodOptionDto {

    private String methodId;
    private String methodName;
    private String signature;
    private String returnTypeName;
    private String[] paramTypeNames;
}
