package com.observe.domain.analysis.mapper;

import com.observe.domain.analysis.model.methods.CompiledMethodInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import com.observe.domain.session.dto.MethodDto;
import com.observe.domain.session.dto.MethodsGeneralDto;
import com.observe.domain.session.dto.SimpleTypeNames;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;

@Mapper(unmappedTargetPolicy = ReportingPolicy.ERROR, imports = SimpleTypeNames.class)
public interface MethodsGeneralMapper extends UuidMapping {

    MethodsGeneralMapper INSTANCE = Mappers.getMapper(MethodsGeneralMapper.class);

    @Mapping(target = "compilersCount", source = "compilers")
    @Mapping(target = "compilationKindsCount", source = "compilationKinds")
    MethodsGeneralDto toDto(CompiledMethodsInfo source);

    @Mapping(target = "methodName", source = "memberName")
    @Mapping(target = "signature", source = "classSignature")
    @Mapping(target = "returnTypeName", expression = "java(SimpleTypeNames.simple(method.getReturnTypeName()))")
    @Mapping(target = "paramTypeNames", expression = "java(SimpleTypeNames.simpleAll(method.getParamTypeNames()))")
    @Mapping(target = "compileId", source = "lastCompileId")
    @Mapping(target = "stale", source = "lastStale")
    @Mapping(target = "iicount", source = "lastiicount")
    @Mapping(target = "lastCompiler", source = "lastNmethodCompiler")
    @Mapping(target = "nativeSize", source = "lastNativeSize")
    @Mapping(target = "totalCompiles", source = "compilerCountsSum")
    @Mapping(target = "queuedSeconds", source = "lastQueuedSeconds")
    @Mapping(target = "compileStartSeconds", source = "lastCompileStartSeconds")
    @Mapping(target = "methodEmitSeconds", source = "lastCompileEmitSeconds")
    MethodDto toMethod(CompiledMethodInfo method);

    List<MethodDto> toMethods(List<CompiledMethodInfo> methods);
}