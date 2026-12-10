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
import java.util.Objects;

@Mapper(
    unmappedTargetPolicy = ReportingPolicy.ERROR,
    imports = {Objects.class, SimpleTypeNames.class}
)
public interface MethodsGeneralMapper {

    MethodsGeneralMapper INSTANCE = Mappers.getMapper(MethodsGeneralMapper.class);

    @Mapping(target = "compiledMemberCount", source = "compiledMemberCount")
    @Mapping(target = "compilationCount", source = "compilationCount")
    @Mapping(target = "emittedCount", source = "emittedCount")
    @Mapping(target = "failedCount", source = "failedCount")
    @Mapping(target = "staleCount", source = "staleCount")
    @Mapping(target = "compilersCount", source = "compilers")
    @Mapping(target = "compilationKindsCount", source = "compilationKinds")
    @Mapping(target = "levelsCount", source = "levelsCount")
    @Mapping(target = "nativeBytesKnown", source = "nativeBytesKnown")
    @Mapping(target = "methods", source = "methods")
    MethodsGeneralDto toDto(CompiledMethodsInfo source);

    // Method identity is required for the detail endpoint; fail instead of returning an unusable row.
    @Mapping(target = "methodId", expression = "java(Objects.requireNonNull(method.getMethodId(), \"methodId\").toString())")
    @Mapping(target = "compileId", source = "lastCompileId")
    @Mapping(target = "methodName", source = "memberName")
    @Mapping(target = "signature", source = "classSignature")
    @Mapping(target = "returnTypeName", expression = "java(SimpleTypeNames.simple(method.getReturnTypeName()))")
    @Mapping(target = "paramTypeNames", expression = "java(SimpleTypeNames.simpleAll(method.getParamTypeNames()))")
    @Mapping(target = "lastCompiler", source = "lastCompiler")
    @Mapping(target = "lastCompilationKind", source = "lastCompilationKind")
    @Mapping(target = "stale", source = "lastStale")
    @Mapping(target = "lastLevel", source = "lastLevel")
    @Mapping(target = "iicount", source = "lastiicount")
    @Mapping(target = "nativeSize", source = "lastNativeSize")
    @Mapping(target = "totalCompiles", source = "compilerCountsSum")
    @Mapping(target = "compilerCounts", source = "compilerCounts")
    @Mapping(target = "queuedSeconds", source = "lastQueuedSeconds")
    @Mapping(target = "compileStartSeconds", source = "lastCompileStartSeconds")
    @Mapping(target = "methodEmitSeconds", source = "lastCompileEmitSeconds")
    MethodDto toMethodDto(CompiledMethodInfo method);

    List<MethodDto> toMethodDtos(List<CompiledMethodInfo> methods);
}