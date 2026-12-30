package com.observe.domain.compiled_methods.mapper;

import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.model.CompilerCompilationCount;
import com.observe.domain.session.dto.methods.CompiledMethodDto;
import com.observe.domain.session.dto.methods.CompiledMethodsDto;
import com.observe.domain.session.dto.methods.CompiledMethodsStatisticsDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;

@Mapper(unmappedTargetPolicy = ReportingPolicy.ERROR, imports = SimpleTypeNames.class)
public interface MethodsGeneralMapper extends UuidMapping {

    MethodsGeneralMapper INSTANCE = Mappers.getMapper(MethodsGeneralMapper.class);

    CompiledMethodsDto toDto(CompiledMethodsInfo source);

    @Mapping(target = "compilersCount", source = "compilers")
    @Mapping(target = "compilationKindsCount", source = "compilationKinds")
    CompiledMethodsStatisticsDto toStatisticsDto(CompiledMethodsInfo source);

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
    @Mapping(target = "queuedMillis", source = "lastQueuedMillis")
    @Mapping(target = "compileStartMillis", source = "lastCompileStartMillis")
    @Mapping(target = "methodEmitMillis", source = "lastCompileEmitMillis")
    CompiledMethodDto toMethod(CompiledMethodInfo method);

    List<CompiledMethodDto> toMethods(List<CompiledMethodInfo> methods);

    CompiledMethodDto.CompilerCompilationCount toCompilerCompilationCountDto(CompilerCompilationCount source);
}